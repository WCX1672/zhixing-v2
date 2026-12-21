"""SSE 契约测试：验证事件信封、顺序、意图与降级行为。"""

from __future__ import annotations

import json
from typing import Any

from fastapi.testclient import TestClient


def _read_events(response) -> list[dict[str, Any]]:
    events: list[dict[str, Any]] = []
    for raw in response.iter_lines():
        line = raw if isinstance(raw, str) else raw.decode("utf-8")
        if line.startswith("data: "):
            events.append(json.loads(line[len("data: "):]))
    return events


def _new_session(client: TestClient, headers: dict[str, str], user_id: int = 7) -> str:
    response = client.post("/session", json={"agentId": 1001, "userId": user_id}, headers=headers)
    assert response.status_code == 200, response.text
    return response.json()["sessionId"]


def test_chat_requires_token(client: TestClient) -> None:
    response = client.post(
        "/chat",
        json={"question": "hi", "sessionId": "x", "agentId": 1001, "userId": 1},
    )
    assert response.status_code == 401


def test_chat_stream_contract(client: TestClient, auth_headers: dict[str, str]) -> None:
    session_id = _new_session(client, auth_headers)
    payload = {
        "question": "帮我推荐一门 Java 课程",
        "sessionId": session_id,
        "agentId": 1001,
        "userId": 7,
    }
    with client.stream("POST", "/chat", json=payload, headers=auth_headers) as response:
        assert response.status_code == 200
        assert response.headers["content-type"].startswith("text/event-stream")
        events = _read_events(response)

    assert events, "SSE 流不应为空"
    assert events[-1]["event"] == "done"
    assert events[-1]["data"]["intent"] == "RECOMMEND"

    trace_ids = {event["traceId"] for event in events}
    assert len(trace_ids) == 1, "同一流必须共享 traceId"
    assert [event["seq"] for event in events] == list(range(1, len(events) + 1))

    texts = [event for event in events if event["event"] == "text"]
    assert texts, "至少应有一条 text 事件"
    assert all(event["data"]["delta"] for event in texts)


def test_tool_failure_degrades_gracefully(client: TestClient, auth_headers: dict[str, str]) -> None:
    """业务网关不可达时，应给出提示并正常收尾，而不是中断连接。"""
    session_id = _new_session(client, auth_headers)
    payload = {
        "question": "这门课多少钱",
        "sessionId": session_id,
        "agentId": 1001,
        "userId": 7,
    }
    with client.stream("POST", "/chat", json=payload, headers=auth_headers) as response:
        events = _read_events(response)

    joined = "".join(event["data"]["delta"] for event in events if event["event"] == "text")
    assert "课程服务暂时不可用" in joined
    assert events[-1]["event"] == "done"


def test_history_and_delete(client: TestClient, auth_headers: dict[str, str]) -> None:
    session_id = _new_session(client, auth_headers)
    payload = {
        "question": "ArrayList 和 LinkedList 有什么区别",
        "sessionId": session_id,
        "agentId": 1001,
        "userId": 7,
    }
    with client.stream("POST", "/chat", json=payload, headers=auth_headers) as response:
        _read_events(response)

    history = client.get(f"/session/{session_id}", params={"userId": 7}, headers=auth_headers)
    assert history.status_code == 200
    messages = history.json()
    assert [message["type"] for message in messages] == ["USER", "ASSISTANT"]

    deleted = client.delete(f"/session/{session_id}", params={"userId": 7}, headers=auth_headers)
    assert deleted.status_code == 200
    assert client.get(f"/session/{session_id}", params={"userId": 7}, headers=auth_headers).status_code == 404