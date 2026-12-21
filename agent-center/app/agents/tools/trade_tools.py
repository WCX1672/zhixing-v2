"""交易域工具：预下单与确认下单严格分开，避免模型「一句话就扣费」。"""

from __future__ import annotations

from typing import Any

from app.agents.tools import http
from app.agents.tools.registry import ToolContext, tool


@tool("pre_place_order", "为指定课程预下单，可带优惠券 ID，返回订单号、优惠金额与应付金额（不会扣费）")
async def pre_place_order(ctx: ToolContext, course_id: int, coupon_id: int | None = None) -> Any:
    body: dict[str, Any] = {"courseId": int(course_id)}
    if coupon_id:
        body["couponId"] = int(coupon_id)
    return await http.post("/ts/orders/pre", ctx, body)


@tool("place_order", "按订单号确认支付预订单，成功后自动把课程加入我的学习")
async def place_order(ctx: ToolContext, order_no: str) -> Any:
    return await http.post("/ts/orders", ctx, {"orderNo": order_no})


def format_pre_order(data: Any) -> str:
    if not data:
        return ""
    discount = data.get("discount")
    coupon_line = ""
    if data.get("couponId"):
        coupon_line = f"已用优惠券：券 ID={data.get('couponId')}，优惠 ￥{discount}\n"
    return (
        f"课程：{data.get('courseName')}（ID={data.get('courseId')}）\n"
        f"订单号：{data.get('orderNo')}\n"
        f"{coupon_line}"
        f"应付金额：￥{data.get('amount')}\n"
        f"有效期至：{data.get('expireTime')}"
    )


def format_order(data: Any) -> str:
    if not data:
        return ""
    return (
        f"订单号：{data.get('orderNo')}\n"
        f"课程：{data.get('courseName')}\n"
        f"金额：￥{data.get('amount')}\n"
        f"状态：{'已支付' if data.get('status') == 'PAID' else data.get('status')}"
    )