"""图节点：意图识别 + 六个业务节点。

每个节点只做三件事：取上下文 → 调工具 → 流式产出文本，避免把业务逻辑写进编排层。
"""

from __future__ import annotations

import logging
from typing import Any, Callable

from langchain_core.messages import AIMessage, HumanMessage
from langchain_core.runnables import RunnableConfig
from langgraph.config import get_stream_writer

from app.agents.state import RouteState
from app.agents.tools import ToolContext, ToolError, registry
from app.agents.tools.coupon_tools import (
    format_available_coupons,
    format_my_coupons,
    pick_best_coupon,
)
from app.agents.tools.course_tools import format_course_detail, format_course_list
from app.agents.tools.interaction_tools import format_points, format_ranking, format_records
from app.agents.tools.knowledge_tools import format_knowledge, sources_of
from app.agents.tools.learning_tools import format_progress
from app.agents.tools.trade_tools import format_order, format_pre_order
from app.llm import get_llm

logger = logging.getLogger(__name__)

Writer = Callable[[dict[str, Any]], None]

# 中文口语里的意图词会干扰关键词检索，先剥离再查
_STOP_WORDS = (
    "课程", "的课", "帮我", "我想要", "我想", "我要", "请问", "推荐", "一门", "适合",
    "有没有", "哪些", "什么", "怎么样", "介绍一下", "介绍", "的", "吗", "呢",
    # 意图词不属于课程名，参与检索只会污染关键词
    "购买", "下单", "报名", "支付", "付款", "买",
    "？", "?", "。", "，", ",",
)

# 有待确认订单时，用户说这些词即视为确认支付
_CONFIRM_WORDS = ("确认", "确定", "支付", "下单", "就它", "好的", "可以", "买了", "付了")

# 用户明确要「领券」时才真正调领取接口，避免问句也被领券
_RECEIVE_WORDS = ("领取", "领券", "领一张", "帮我领", "我要领")


def extract_keyword(question: str) -> str:
    text = question
    for word in _STOP_WORDS:
        text = text.replace(word, " ")
    return " ".join(text.split())[:20]


def _has_items(data: Any) -> bool:
    return bool(data and isinstance(data, dict) and data.get("list"))


async def _search_courses(ctx: ToolContext, question: str) -> Any:
    """先按提取的关键词检索；无命中则回退到热门课程，避免“什么都查不到”。"""
    data = await registry.call("query_courses", ctx, keyword=extract_keyword(question), size=3)
    if not _has_items(data):
        logger.info("关键词检索无命中，回退热门课程")
        data = await registry.call("query_courses", ctx, keyword="", size=3)
    return data


def _writer() -> Writer:
    try:
        return get_stream_writer()  # type: ignore[return-value]
    except Exception:  # 非流式调用（如单测）时降级为丢弃
        return lambda _chunk: None


def _question(state: RouteState) -> str:
    for message in reversed(state["messages"]):
        if isinstance(message, HumanMessage):
            return str(message.content)
    return ""


def _ctx(config: RunnableConfig) -> ToolContext:
    cfg = config.get("configurable", {}) if config else {}
    return ToolContext(
        user_token=str(cfg.get("user_token", "")),
        trace_id=str(cfg.get("trace_id", "-")),
        session_id=str(cfg.get("session_id", "")),
        user_id=int(cfg.get("user_id", 0) or 0),
    )


async def _emit_answer(writer: Writer, question: str, intent: str, context: str) -> str:
    text = ""
    async for delta in get_llm().stream_answer(question=question, intent=intent, context=context):
        text += delta
        writer({"kind": "text", "delta": delta})
    return text


async def intent_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    question = _question(state)
    # 先看有没有待确认订单：确认语必须落到 confirm 节点，不能交给模型「自由发挥」
    if state.get("pending_order_no") and any(word in question for word in _CONFIRM_WORDS):
        logger.info("命中待确认订单，路由到 CONFIRM")
        return {"intent": "CONFIRM"}
    intent = await get_llm().classify_intent(question)
    logger.info("intent=%s trace=%s", intent, (config or {}).get("configurable", {}).get("trace_id"))
    return {"intent": intent}


async def recommend_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    writer = _writer()
    question = _question(state)
    context = ""
    try:
        data = await _search_courses(_ctx(config), question)
        writer({"kind": "tool_result", "name": "query_courses", "result": data or {}})
        context = format_course_list(data)
    except ToolError as exc:
        logger.warning("query_courses failed: %s", exc)
        writer({"kind": "text", "delta": "（课程服务暂时不可用，先给你通用建议）\n\n"})
    text = await _emit_answer(writer, question, "RECOMMEND", context)
    return {"messages": [AIMessage(content=text)]}


async def consult_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    writer = _writer()
    question = _question(state)
    ctx = _ctx(config)
    context = ""
    try:
        courses = await _search_courses(ctx, question)
        writer({"kind": "tool_result", "name": "query_courses", "result": courses or {}})
        items = (courses or {}).get("list") or []
        if items:
            detail = await registry.call("query_course_detail", ctx, course_id=items[0]["id"])
            writer({"kind": "tool_result", "name": "query_course_detail", "result": detail or {}})
            context = format_course_detail(detail)
    except ToolError as exc:
        logger.warning("consult tools failed: %s", exc)
        writer({"kind": "text", "delta": "（课程服务暂时不可用，我先按常识回答）\n\n"})
    text = await _emit_answer(writer, question, "CONSULT", context)
    return {"messages": [AIMessage(content=text)]}


async def progress_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    writer = _writer()
    question = _question(state)
    context = ""
    try:
        data = await registry.call("query_my_progress", _ctx(config))
        writer({"kind": "tool_result", "name": "query_my_progress", "result": data or {}})
        context = format_progress(data)
    except ToolError as exc:
        logger.warning("query_my_progress failed: %s", exc)
        writer({"kind": "text", "delta": "（学习服务暂时不可用，稍后再试）\n\n"})
    text = await _emit_answer(writer, question, "PROGRESS", context)
    return {"messages": [AIMessage(content=text)]}


async def coupon_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    """先看我的券，再看能领的券；只有用户明确说「领」时才真的领。"""
    writer = _writer()
    question = _question(state)
    ctx = _ctx(config)
    sections: list[str] = []
    try:
        available = await registry.call("query_available_coupons", ctx)
        writer({"kind": "tool_result", "name": "query_available_coupons", "result": available or {}})
        if any(word in question for word in _RECEIVE_WORDS):
            target = _first_receivable(available)
            if target is None:
                writer({"kind": "text", "delta": "能领的券都已经领过了，我把你已有的券列出来。\n\n"})
            else:
                received = await registry.call("receive_coupon", ctx, template_id=int(target["id"]))
                writer({"kind": "tool_result", "name": "receive_coupon", "result": received or {}})
                sections.append(f"本次领取成功：{received.get('title')}（券 ID={received.get('id')}）")
                # 领完重新拉一次，避免上下文里还是旧状态
                available = await registry.call("query_available_coupons", ctx)

        mine = await registry.call("query_my_coupons", ctx)
        writer({"kind": "tool_result", "name": "query_my_coupons", "result": mine or {}})
        my_text = format_my_coupons(mine)
        available_text = format_available_coupons(available)
        if my_text:
            sections.append(f"我的券：\n{my_text}")
        if available_text:
            sections.append(f"可领取的券：\n{available_text}")
    except ToolError as exc:
        logger.warning("coupon tools failed: %s", exc)
        writer({"kind": "text", "delta": "（优惠券服务暂时不可用，稍后再试）\n\n"})
    context = "\n\n".join(sections)
    text = await _emit_answer(writer, question, "COUPON", context)
    return {"messages": [AIMessage(content=text)]}


async def points_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    """积分余额 + 最近明细。"""
    writer = _writer()
    question = _question(state)
    ctx = _ctx(config)
    sections: list[str] = []
    try:
        account = await registry.call("query_my_points", ctx)
        writer({"kind": "tool_result", "name": "query_my_points", "result": account or {}})
        records = await registry.call("query_points_records", ctx, size=5)
        writer({"kind": "tool_result", "name": "query_points_records", "result": records or {}})
        account_text = format_points(account)
        if account_text:
            sections.append(account_text)
        records_text = format_records(records)
        if records_text:
            sections.append(f"最近明细：\n{records_text}")
    except ToolError as exc:
        logger.warning("points tools failed: %s", exc)
        writer({"kind": "text", "delta": "（积分服务暂时不可用，稍后再试）\n\n"})
    text = await _emit_answer(writer, question, "POINTS", "\n\n".join(sections))
    return {"messages": [AIMessage(content=text)]}


async def ranking_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    """排行榜。周期从问题里推断，问不出来就按本周。"""
    writer = _writer()
    question = _question(state)
    period = "ALL" if any(word in question for word in ("总榜", "全部", "累计")) else (
        "MONTH" if "月" in question else "WEEK")
    context = ""
    try:
        data = await registry.call("query_ranking", _ctx(config), period=period)
        writer({"kind": "tool_result", "name": "query_ranking", "result": data or {}})
        context = format_ranking(data)
    except ToolError as exc:
        logger.warning("query_ranking failed: %s", exc)
        writer({"kind": "text", "delta": "（排行榜暂时不可用，稍后再试）\n\n"})
    text = await _emit_answer(writer, question, "RANKING", context)
    return {"messages": [AIMessage(content=text)]}


def _first_receivable(available: Any) -> dict[str, Any] | None:
    items = available if isinstance(available, list) else (available or {}).get("list") or []
    for item in items:
        if not item.get("received") and int(item.get("remaining") or 0) > 0:
            return item
    return None


async def _best_coupon_id(ctx: ToolContext, writer: Writer, course: dict[str, Any]) -> int | None:
    """下单前自动挑最优券。券服务异常不影响下单，宁可少省一点也别卡住流程。"""
    try:
        coupons = await registry.call("query_my_coupons", ctx, status="UNUSED")
        writer({"kind": "tool_result", "name": "query_my_coupons", "result": coupons or {}})
    except ToolError as exc:
        logger.warning("query_my_coupons failed: %s", exc)
        return None
    best = pick_best_coupon(coupons, course.get("price", 0))
    return int(best["id"]) if best else None


async def buy_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    """第一步只预下单，并把订单号写进图状态，等用户下一轮确认。"""
    writer = _writer()
    question = _question(state)
    ctx = _ctx(config)
    context = ""
    order_no = ""
    try:
        courses = await _search_courses(ctx, question)
        writer({"kind": "tool_result", "name": "query_courses", "result": courses or {}})
        items = (courses or {}).get("list") or []
        if not items:
            writer({"kind": "text", "delta": "没找到可下单的课程，换个课程名再试试。\n\n"})
            text = await _emit_answer(writer, question, "BUY", "")
            return {"messages": [AIMessage(content=text)]}
        coupon_id = await _best_coupon_id(ctx, writer, items[0])
        try:
            pre_order = await registry.call("pre_place_order", ctx, course_id=items[0]["id"],
                                            coupon_id=coupon_id)
        except ToolError as exc:
            if not coupon_id:
                raise
            # 券不可用（过期/门槛变化）时回退无券下单，不让用户卡住
            logger.warning("带券预下单失败，回退为无券: %s", exc)
            writer({"kind": "text", "delta": "（优惠券不可用，已按原价下单）\n\n"})
            pre_order = await registry.call("pre_place_order", ctx, course_id=items[0]["id"])
        writer({"kind": "tool_result", "name": "pre_place_order", "result": pre_order or {}})
        context = format_pre_order(pre_order)
        order_no = str((pre_order or {}).get("orderNo") or "")
    except ToolError as exc:
        logger.warning("pre_place_order failed: %s", exc)
        writer({"kind": "text", "delta": f"（预下单失败：{exc}）\n\n"})
    text = await _emit_answer(writer, question, "BUY", context)
    return {"messages": [AIMessage(content=text)], "pending_order_no": order_no}


async def confirm_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    """第二步：真正提交订单。无论成功失败都要清空待确认订单，避免重复扣费。"""
    writer = _writer()
    question = _question(state)
    ctx = _ctx(config)
    order_no = str(state.get("pending_order_no") or "")
    context = ""
    if not order_no:
        writer({"kind": "text", "delta": "当前没有待确认的订单，先说想报哪门课吧。\n\n"})
    else:
        try:
            order = await registry.call("place_order", ctx, order_no=order_no)
            writer({"kind": "tool_result", "name": "place_order", "result": order or {}})
            context = format_order(order)
        except ToolError as exc:
            logger.warning("place_order failed: %s", exc)
            writer({"kind": "text", "delta": f"（下单失败：{exc}）\n\n"})
    text = await _emit_answer(writer, question, "CONFIRM", context)
    return {"messages": [AIMessage(content=text)], "pending_order_no": ""}


async def knowledge_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    writer = _writer()
    question = _question(state)
    context = ""
    try:
        data = await registry.call("search_knowledge", _ctx(config), query=question)
        sources = sources_of(data)
        writer({"kind": "tool_result", "name": "search_knowledge",
                "result": {"sources": sources, "total": len(sources)}})
        context = format_knowledge(data)
    except ToolError as exc:
        logger.warning("knowledge search failed: %s", exc)
    text = await _emit_answer(writer, question, "KNOWLEDGE", context)
    return {"messages": [AIMessage(content=text)]}


async def unknown_node(state: RouteState, config: RunnableConfig) -> dict[str, Any]:
    writer = _writer()
    question = _question(state)
    text = await _emit_answer(writer, question, "UNKNOWN", "")
    return {"messages": [AIMessage(content=text)]}