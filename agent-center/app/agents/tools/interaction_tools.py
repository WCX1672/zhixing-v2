"""互动域工具：我的积分、积分明细、积分排行榜。"""

from __future__ import annotations

from typing import Any

from app.agents.tools import http
from app.agents.tools.registry import ToolContext, tool

_PERIOD_TEXT = {"WEEK": "本周", "MONTH": "本月", "ALL": "总榜"}


@tool("query_my_points", "查询我的积分余额与累计积分")
async def query_my_points(ctx: ToolContext) -> Any:
    return await http.get("/it/points/my", ctx)


@tool("query_points_records", "查询我最近的积分明细（默认 5 条）")
async def query_points_records(ctx: ToolContext, size: int = 5) -> Any:
    return await http.get("/it/points/records", ctx, {"size": int(size)})


@tool("query_ranking", "查询积分排行榜，period 支持 WEEK/MONTH/ALL")
async def query_ranking(ctx: ToolContext, period: str = "WEEK") -> Any:
    return await http.get("/it/rankings", ctx, {"period": period or "WEEK", "size": 10})


def format_points(account: Any) -> str:
    if not account:
        return ""
    return f"当前积分：{account.get('balance', 0)}，累计获得：{account.get('total', 0)}"


def format_records(data: Any) -> str:
    items = data if isinstance(data, list) else (data or {}).get("list") or []
    if not items:
        return ""
    lines: list[str] = []
    for index, item in enumerate(items, start=1):
        change = int(item.get("change") or 0)
        sign = "+" if change >= 0 else ""
        lines.append(
            f"{index}. {item.get('reason')}（{sign}{change}，余额 {item.get('balanceAfter')}，"
            f"{str(item.get('createTime') or '')[:16]}）"
        )
    return "\n".join(lines)


def format_ranking(data: Any) -> str:
    if not data:
        return ""
    items = data.get("items") or []
    if not items:
        return ""
    period = _PERIOD_TEXT.get(str(data.get("period")), str(data.get("period")))
    lines = [f"{period}榜单："]
    for item in items:
        lines.append(f"{item.get('rank')}. {item.get('nickname')}（{item.get('points')} 分）")
    return "\n".join(lines)