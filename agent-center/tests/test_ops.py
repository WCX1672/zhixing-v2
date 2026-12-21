"""治理接口测试：指标可采集、审计需鉴权且能记录工具失败。"""

from __future__ import annotations

import json
from typing import Any

from fastapi.testclient import TestClient


def _read_frames(response) -> list[dict[str, Any]]:
    frames: list[dict[str, Any]] = []
    for raw in response.iter_lines():
        line = raw if isinstance(raw, str) else raw.decode("utf-8")
        if line.startswith("data: "):
            frames.append(json.loads(line[len("data: "):]))
    return frames


def _chat(client: TestClient, headers: dict[str, str], user_id: int, question: str) -> None:
    session = client.post("/session", json={"agentId": 1001, "userId": user_id}, headers=headers)
    session_id = session.json()["sessionId"]
    payload = {"question": question, "sessionId": session_id, "agentId": 1001, "userId": user_id}
    with client.stream("POST", "/chat", json=payload, headers=headers) as response:
        assert response.status_code == 200
        _read_frames(response)


def test_metrics_endpoint_exposes_prometheus_text(
    client: TestClient, auth_headers: dict[str, str]
) -> None:
    _chat(client, auth_headers, 31, "帮我推荐一门课程")

    response = client.get("/ops/metrics")
    assert response.status_code == 200
    text = response.text
    assert "# TYPE agent_chat_requests_total counter" in text
    assert "agent_sse_frames_total" in text
    assert "agent_http_request_duration_ms_bucket" in text


def test_audit_requires_token(client: TestClient) -> None:
    assert client.get("/ops/audit").status_code == 401


def test_tool_failure_is_audited(client: TestClient, auth_headers: dict[str, str]) -> None:
    """conftest 把业务网关指向不可达地址，工具必然失败，正好验证审计与降级。"""
    _chat(client, auth_headers, 32, "这门课多少钱")

    rows = client.get("/ops/audit", params={"limit": 50}, headers=auth_headers).json()
    failures = [row for row in rows if row["tool"] == "query_courses" and row["status"] == "ERROR"]
    assert failures, "工具失败必须留下审计记录"
    assert failures[0]["session_id"]
    assert failures[0]["duration_ms"] >= 0
    assert failures[0]["message"]