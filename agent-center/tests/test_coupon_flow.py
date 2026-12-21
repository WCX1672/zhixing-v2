"""优惠券链路测试：查询券 → 明确说「领取」才真领 → 最优券选择规则。"""

from __future__ import annotations

import json
import threading
from decimal import Decimal
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

import pytest
from fastapi.testclient import TestClient

from app.agents.tools.coupon_tools import discount_of, pick_best_coupon
from app.core.config import settings

_USER_ID = 31


class _FakeCouponGateway(BaseHTTPRequestHandler):
    """只实现优惠券相关的 3 个接口，状态保存在类上便于断言。"""

    received: bool = False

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
        if self.path.startswith("/cp/coupons/my"):
            data = [self._coupon()] if self.received else []
            self._send({"code": 200, "message": "ok", "data": data})
        elif self.path.startswith("/cp/coupons"):
            self._send({"code": 200, "message": "ok", "data": [
                {"id": 3, "title": "满 500 减 80", "type": "CASH", "threshold": 500,
                 "discount": 80, "remaining": 5 if not self.received else 4,
                 "received": self.received}
            ]})
        else:
            self._send({"code": 404, "message": "not found", "data": None})

    def do_POST(self) -> None:  # noqa: N802
        # 先把请求体读完再响应，否则客户端可能收到 ReadError
        length = int(self.headers.get("Content-Length", "0"))
        if length:
            self.rfile.read(length)
        if self.path.startswith("/cp/coupons/") and self.path.endswith("/receive"):
            type(self).received = True
            self._send({"code": 200, "message": "ok", "data": self._coupon()})
        else:
            self._send({"code": 404, "message": "not found", "data": None})

    @staticmethod
    def _coupon() -> dict[str, Any]:
        return {"id": 7001, "templateId": 3, "title": "满 500 减 80", "type": "CASH",
                "threshold": 500, "discount": 80, "status": "UNUSED",
                "expireTime": "2026-12-30T00:00:00"}


@pytest.fixture(scope="module")
def fake_coupon_gateway() -> Any:
    _FakeCouponGateway.received = False
    server = ThreadingHTTPServer(("127.0.0.1", 0), _FakeCouponGateway)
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


def _session(client: TestClient, headers: dict[str, str]) -> str:
    response = client.post("/session", json={"agentId": 1001, "userId": _USER_ID}, headers=headers)
    return response.json()["sessionId"]


def test_query_coupons(client: TestClient, auth_headers: dict[str, str], fake_coupon_gateway: Any) -> None:
    frames = _chat(client, auth_headers, _session(client, auth_headers), "我有哪些优惠券")
    assert frames[-1]["data"]["intent"] == "COUPON"
    names = [frame["data"]["name"] for frame in frames if frame["event"] == "tool_result"]
    assert "query_available_coupons" in names
    assert "query_my_coupons" in names
    assert "receive_coupon" not in names, "只是查询，不能顺手领券"


def test_receive_coupon_only_when_asked(
    client: TestClient, auth_headers: dict[str, str], fake_coupon_gateway: Any
) -> None:
    frames = _chat(client, auth_headers, _session(client, auth_headers), "帮我领一张优惠券")
    assert frames[-1]["data"]["intent"] == "COUPON"
    names = [frame["data"]["name"] for frame in frames if frame["event"] == "tool_result"]
    assert "receive_coupon" in names
    joined = "".join(frame["data"]["delta"] for frame in frames if frame["event"] == "text")
    assert "领取" in joined


def test_pick_best_coupon_prefers_largest_discount() -> None:
    coupons = [
        {"id": 1, "type": "CASH", "threshold": 0, "discount": 20, "status": "UNUSED"},
        {"id": 2, "type": "CASH", "threshold": 500, "discount": 80, "status": "UNUSED"},
        {"id": 3, "type": "DISCOUNT", "threshold": 0, "discount": 0.9, "status": "UNUSED"},
        {"id": 4, "type": "CASH", "threshold": 0, "discount": 999, "status": "USED"},
    ]
    best = pick_best_coupon(coupons, 1000)
    # 1000 元订单：九折省 100，满减只省 80，应选折扣券
    assert best is not None and best["id"] == 3


def test_pick_best_coupon_skips_threshold() -> None:
    coupons = [{"id": 2, "type": "CASH", "threshold": 500, "discount": 80, "status": "UNUSED"}]
    assert pick_best_coupon(coupons, 200) is None


def test_discount_rules_match_backend() -> None:
    cash = {"type": "CASH", "threshold": 500, "discount": 80}
    assert discount_of(cash, Decimal("300")) == Decimal("0.00")
    assert discount_of(cash, Decimal("800")) == Decimal("80.00")
    rate = {"type": "DISCOUNT", "threshold": 0, "discount": 0.9}
    assert discount_of(rate, Decimal("1000")) == Decimal("100.00")