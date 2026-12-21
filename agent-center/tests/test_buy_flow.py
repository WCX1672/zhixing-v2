"""两段式下单流程测试：预下单 → 用户确认 → 提交订单，全程不依赖真实业务服务。"""

from __future__ import annotations

import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

import pytest
from fastapi.testclient import TestClient

from app.core.config import settings

_USER_ID = 21


class _FakeGateway(BaseHTTPRequestHandler):
    """最小业务网关替身：只实现测试用到的 4 个接口。"""

    orders: dict[str, dict[str, Any]] = {}

    def log_message(self, *args: Any) -> None:  # 静音
        return

    def _send(self, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:  # noqa: N802
        if self.path.startswith("/cs/courses"):
            self._send({"code": 200, "message": "ok", "data": {"list": [
                {"id": 1, "name": "Java 进阶编程实战", "price": 1680, "lessonCount": 128}
            ], "total": 1}})
        elif self.path.startswith("/cp/coupons/my"):
            self._send({"code": 200, "message": "ok", "data": [
                {"id": 9001, "templateId": 3, "title": "满 500 减 80", "type": "CASH",
                 "threshold": 500, "discount": 80, "status": "UNUSED",
                 "expireTime": "2026-12-30T00:00:00"}
            ]})
        elif self.path.startswith("/cp/coupons"):
            self._send({"code": 200, "message": "ok", "data": [
                {"id": 3, "title": "满 500 减 80", "type": "CASH", "threshold": 500,
                 "discount": 80, "remaining": 10, "received": True}
            ]})
        elif self.path.startswith("/ls/progress/my"):
            self._send({"code": 200, "message": "ok", "data": {
                "courses": [{"courseId": 1, "courseName": "Java 进阶编程实战", "totalLessons": 4,
                             "learnedLessons": 2, "percent": 50, "lastLessonName": "环境准备"}],
                "totalLessons": 4, "learnedLessons": 2}})
        else:
            self._send({"code": 404, "message": "not found", "data": None})

    def do_POST(self) -> None:  # noqa: N802
        length = int(self.headers.get("Content-Length", "0"))
        body = json.loads(self.rfile.read(length) or b"{}")
        if self.path == "/ts/orders/pre":
            # 带券时按券服务算好的价格返回，模拟交易域已扣减
            coupon_id = body.get("couponId")
            order = {"orderNo": "ZX0001", "courseId": body.get("courseId"), "courseName": "Java 进阶编程实战",
                     "amount": 1600 if coupon_id else 1680, "couponId": coupon_id,
                     "discount": 80 if coupon_id else 0, "expireTime": "2026-12-16T20:00:00"}
            self.orders["ZX0001"] = order
            self._send({"code": 200, "message": "ok", "data": order})
        elif self.path == "/ts/orders":
            order = dict(self.orders.get(body.get("orderNo"), {}), status="PAID")
            self._send({"code": 200, "message": "ok", "data": order})
        else:
            self._send({"code": 404, "message": "not found", "data": None})


@pytest.fixture(scope="module")
def fake_gateway() -> Any:
    server = ThreadingHTTPServer(("127.0.0.1", 0), _FakeGateway)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    original = settings.business_gateway_url
    settings.business_gateway_url = f"http://127.0.0.1:{server.server_address[1]}"
    yield server
    settings.business_gateway_url = original
    server.shutdown()


def _frames(response) -> list[dict[str, Any]]:
    result: list[dict[str, Any]] = []
    for raw in response.iter_lines():
        line = raw if isinstance(raw, str) else raw.decode("utf-8")
        if line.startswith("data: "):
            result.append(json.loads(line[len("data: "):]))
    return result


def _chat(client: TestClient, headers: dict[str, str], session_id: str, question: str) -> list[dict[str, Any]]:
    payload = {"question": question, "sessionId": session_id, "agentId": 1001, "userId": _USER_ID}
    with client.stream("POST", "/chat", json=payload, headers=headers) as response:
        assert response.status_code == 200
        return _frames(response)


def test_buy_then_confirm(client: TestClient, auth_headers: dict[str, str], fake_gateway: Any) -> None:
    session = client.post("/session", json={"agentId": 1001, "userId": _USER_ID}, headers=auth_headers)
    session_id = session.json()["sessionId"]

    first = _chat(client, auth_headers, session_id, "我想购买 Java 进阶编程实战")
    tool_names = [frame["data"]["name"] for frame in first if frame["event"] == "tool_result"]
    assert "pre_place_order" in tool_names
    assert "place_order" not in tool_names, "第一轮不应直接支付"
    pre_order = [frame["data"]["result"] for frame in first
                 if frame["event"] == "tool_result" and frame["data"]["name"] == "pre_place_order"][0]
    assert pre_order["couponId"] == 9001, "应自动挑选优惠最大的可用券"
    assert pre_order["amount"] == 1600
    joined = "".join(frame["data"]["delta"] for frame in first if frame["event"] == "text")
    assert "确认" in joined
    assert first[-1]["data"]["intent"] == "BUY"

    second = _chat(client, auth_headers, session_id, "确认支付")
    assert second[-1]["data"]["intent"] == "CONFIRM"
    placed = [frame["data"] for frame in second if frame["event"] == "tool_result" and
              frame["data"]["name"] == "place_order"]
    assert placed and placed[0]["result"]["status"] == "PAID"

    # 订单已清空：再说一次「确认」不会重复下单
    third = _chat(client, auth_headers, session_id, "确认")
    assert third[-1]["data"]["intent"] != "CONFIRM"


def test_progress_tool(client: TestClient, auth_headers: dict[str, str], fake_gateway: Any) -> None:
    session = client.post("/session", json={"agentId": 1001, "userId": _USER_ID}, headers=auth_headers)
    session_id = session.json()["sessionId"]
    frames = _chat(client, auth_headers, session_id, "我的学习进度")
    assert frames[-1]["data"]["intent"] == "PROGRESS"
    result = [frame["data"] for frame in frames if frame["event"] == "tool_result"][0]["result"]
    assert result["courses"][0]["courseName"] == "Java 进阶编程实战"
    joined = "".join(frame["data"]["delta"] for frame in frames if frame["event"] == "text")
    assert "50%" in joined