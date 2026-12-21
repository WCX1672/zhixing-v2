"""优惠券域工具：查询/领取我的券，并在下单前挑出最优券。

优惠金额由券服务计算，这里只是「选哪张」的本地估算，用于决定下单时带哪张券；
真正的金额校验在交易域预下单里完成，前端改不了。
"""

from __future__ import annotations

from decimal import ROUND_HALF_UP, Decimal
from typing import Any

from app.agents.tools import http
from app.agents.tools.registry import ToolContext, tool

_CENT = Decimal("0.01")
_STATUS_TEXT = {"UNUSED": "未使用", "USED": "已使用", "EXPIRED": "已过期"}


@tool("query_my_coupons", "查询我的优惠券，可按状态过滤（UNUSED/USED/EXPIRED，空表示全部）")
async def query_my_coupons(ctx: ToolContext, status: str = "") -> Any:
    params = {"status": status} if status else None
    return await http.get("/cp/coupons/my", ctx, params)


@tool("query_available_coupons", "查询当前可领取的优惠券列表（含是否已领）")
async def query_available_coupons(ctx: ToolContext) -> Any:
    return await http.get("/cp/coupons", ctx)


@tool("receive_coupon", "按券模板 ID 领取优惠券")
async def receive_coupon(ctx: ToolContext, template_id: int) -> Any:
    return await http.post(f"/cp/coupons/{int(template_id)}/receive", ctx)


def format_my_coupons(data: Any) -> str:
    """把券列表压成紧凑文本；没有券时返回空串，由节点决定播报话术。"""
    items = data if isinstance(data, list) else (data or {}).get("list") or []
    if not items:
        return ""
    lines: list[str] = []
    for index, item in enumerate(items, start=1):
        value = _value_text(item)
        status = _STATUS_TEXT.get(str(item.get("status")), str(item.get("status")))
        lines.append(
            f"{index}. {item.get('title')}（{value}，订单满￥{_amount(item.get('threshold'))}可用，"
            f"状态：{status}，有效期至 {str(item.get('expireTime') or '-')[:10]}，券 ID={item.get('id')}）"
        )
    return "\n".join(lines)


def format_available_coupons(data: Any) -> str:
    items = data if isinstance(data, list) else (data or {}).get("list") or []
    if not items:
        return ""
    lines: list[str] = []
    for index, item in enumerate(items, start=1):
        flag = "已领取" if item.get("received") else f"剩余 {item.get('remaining', 0)} 张"
        lines.append(
            f"{index}. {item.get('title')}（{_value_text(item)}，订单满￥{_amount(item.get('threshold'))}可用，"
            f"{flag}，模板 ID={item.get('id')}）"
        )
    return "\n".join(lines)


def pick_best_coupon(coupons: Any, amount: Any) -> dict[str, Any] | None:
    """在未使用且满足门槛的券里挑优惠最大的一张；都不满足返回 None。"""
    items = coupons if isinstance(coupons, list) else (coupons or {}).get("list") or []
    price = _decimal(amount)
    best: dict[str, Any] | None = None
    best_discount = Decimal("0.00")
    for item in items:
        if str(item.get("status")) != "UNUSED":
            continue
        discount = discount_of(item, price)
        if discount > best_discount:
            best, best_discount = item, discount
    return best


def discount_of(coupon: dict[str, Any], amount: Decimal) -> Decimal:
    """与券服务保持同一套算价规则：满减取 min(减免额, 订单额)，折扣按 (1-折扣率) 折算。"""
    threshold = _decimal(coupon.get("threshold"))
    if amount <= 0 or amount < threshold:
        return Decimal("0.00")
    discount = _decimal(coupon.get("discount"))
    if str(coupon.get("type")) == "DISCOUNT":
        if discount <= 0 or discount >= 1:
            return Decimal("0.00")
        return (amount * (Decimal("1") - discount)).quantize(_CENT, rounding=ROUND_HALF_UP)
    return min(discount, amount).quantize(_CENT, rounding=ROUND_HALF_UP)


def _decimal(value: Any) -> Decimal:
    try:
        return Decimal(str(value)) if value is not None else Decimal("0")
    except Exception:
        return Decimal("0")


def _amount(value: Any) -> str:
    return str(_decimal(value).quantize(_CENT, rounding=ROUND_HALF_UP))


def _value_text(item: dict[str, Any]) -> str:
    if str(item.get("type")) == "DISCOUNT":
        return f"{(_decimal(item.get('discount')) * 10).normalize()}折"
    return f"减￥{_amount(item.get('discount'))}"