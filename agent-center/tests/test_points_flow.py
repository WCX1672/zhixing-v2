"""积分与排行榜链路测试：意图、工具调用与周期推断。"""

from __future__ import annotations

import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any
from urllib.parse import parse_qs, urlparse

import pytest
from fastapi.testclient import TestClient

from app.core.config import settings

_USER_ID = 41


class _FakePointsGateway(BaseHTTPRequestHandler):
    """只实现积分与榜单接口，记录最近一次榜单请求的周期。"""

    last_period: str = ""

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
        path = urlparse(self.path)
        query = parse_qs(path.query)
        if path.path == "/it/points/my":
            self._send({"code": 200, "message": "ok", "data": {
                "userId": _USER_ID, "nickname": "讲师阿涛", "balance": 120, "total": 140}})
        elif path.path == "/it/points/records":
            self._send({"code": 200, "message": "ok", "data": [
                {"id": 1, "bizNo": "LESSON:1", "reason": "学完《环境准备》", "change": 5,
                 "balanceAfter": 120, "createTime": "2026-12-16T10:00:00"}
            ]})
        elif path.path == "/it/rankings":
            type(self).last_period = (query.get("period") or ["WEEK"])[0]
            self._send({"code": 200, "message": "ok", "data": {
                "period": self.last_period,
                "updatedAt": "2026-12-16T10:00:00",
                "items": [{"rank": 1, "userId": _USER_ID, "nickname": "讲师阿涛", "points": 120}],
            }})
        else:
            self._send({"code": 404, "message": "not found", "data": None})


@pytest.fixture(scope="module")
def fake_points_gateway() -> Any:
    _FakePointsGateway.last_period = ""
    server = ThreadingHTTPServer(("127.0.0.1", 0), _FakePointsGateway)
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
    return client.post("/session", json={"agentId": 1001, "userId": _USER_ID},
                       headers=headers).json()["sessionId"]


def test_points_intent_returns_balance(
    client: TestClient, auth_headers: dict[str, str], fake_points_gateway: Any
) -> None:
    frames = _chat(client, auth_headers, _session(client, auth_headers), "我有多少积分")
    assert frames[-1]["data"]["intent"] == "POINTS"
    names = [frame["data"]["name"] for frame in frames if frame["event"] == "tool_result"]
    assert "query_my_points" in names and "query_points_records" in names
    joined = "".join(frame["data"]["delta"] for frame in frames if frame["event"] == "text")
    assert "120" in joined


def test_ranking_period_inference(
    client: TestClient, auth_headers: dict[str, str], fake_points_gateway: Any
) -> None:
    week = _chat(client, auth_headers, _session(client, auth_headers), "本周榜单都有谁")
    assert week[-1]["data"]["intent"] == "RANKING"
    assert _FakePointsGateway.last_period == "WEEK"

    month = _chat(client, auth_headers, _session(client, auth_headers), "本月排行榜呢")
    assert month[-1]["data"]["intent"] == "RANKING"
    assert _FakePointsGateway.last_period == "MONTH", "问「本月」时不能还查本周"

    joined = "".join(frame["data"]["delta"] for frame in month if frame["event"] == "text")
    assert "讲师阿涛" in joined