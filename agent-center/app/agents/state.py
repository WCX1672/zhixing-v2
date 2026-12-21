"""图状态与意图映射。"""

from __future__ import annotations

from typing import Annotated, TypedDict

from langchain_core.messages import BaseMessage
from langgraph.graph.message import add_messages


class RouteState(TypedDict, total=False):
    messages: Annotated[list[BaseMessage], add_messages]
    intent: str
    # 已预下单但用户尚未确认的订单号。放在图状态里由 checkpointer 持久化，
    # 这样「确认支付」跨轮次也能对上账，不依赖前端传参。
    pending_order_no: str


INTENT_TO_NODE: dict[str, str] = {
    "RECOMMEND": "recommend",
    "CONSULT": "consult",
    "KNOWLEDGE": "knowledge",
    "PROGRESS": "progress",
    "COUPON": "coupon",
    "POINTS": "points",
    "RANKING": "ranking",
    "BUY": "buy",
    "CONFIRM": "confirm",
    "UNKNOWN": "unknown",
}