"""SSE 契约测试：每一帧都必须通过 contracts/sse-event.schema.json 校验。"""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

import jsonschema
import pytest
from fastapi.testclient import TestClient

_SCHEMA_PATH = Path(__file__).resolve().parents[2] / "contracts" / "sse-event.schema.json"
_SCHEMA = json.loads(_SCHEMA_PATH.read_text(encoding="utf-8"))

ALLOWED_EVENTS = {"text", "tool_result", "done", "error"}


def _read_frames(response) -> list[dict[str, Any]]:
    frames: list[dict[str, Any]] = []
    for raw in response.iter_lines():
        line = raw if isinstance(raw, str) else raw.decode("utf-8")
        if line.startswith("data: "):
            frames.append(json.loads(line[len("data: "):]))
    return frames


def _session(client: TestClient, headers: dict[str, str], user_id: int = 11) -> str:
    response = client.post("/session", json={"agentId": 1001, "userId": user_id}, headers=headers)
    assert response.status_code == 200, response.text
    return response.json()["sessionId"]


@pytest.mark.parametrize(
    ("question", "intent"),
    [
        ("帮我推荐一门零基础的课程", "RECOMMEND"),
        ("这门课多少钱", "CONSULT"),
        ("我的学习进度怎么样了", "PROGRESS"),
        ("我想购买这门课", "BUY"),
        ("Spring 事务为什么会失效", "KNOWLEDGE"),
        ("今天天气不错", "UNKNOWN"),
    ],
)
def test_every_frame_matches_schema(
    client: TestClient, auth_headers: dict[str, str], question: str, intent: str
) -> None:
    session_id = _session(client, auth_headers)
    payload = {"question": question, "sessionId": session_id, "agentId": 1001, "userId": 11}
    with client.stream("POST", "/chat", json=payload, headers=auth_headers) as response:
        assert response.status_code == 200
        frames = _read_frames(response)

    assert frames, "SSE 流不应为空"
    for frame in frames:
        jsonschema.validate(instance=frame, schema=_SCHEMA)

    assert {frame["event"] for frame in frames} <= ALLOWED_EVENTS
    assert [frame["seq"] for frame in frames] == list(range(1, len(frames) + 1))
    assert len({frame["traceId"] for frame in frames}) == 1
    assert frames[-1]["event"] == "done"
    assert frames[-1]["data"]["intent"] == intent


def test_text_frame_never_empty(client: TestClient, auth_headers: dict[str, str]) -> None:
    session_id = _session(client, auth_headers)
    payload = {"question": "你好", "sessionId": session_id, "agentId": 1001, "userId": 11}
    with client.stream("POST", "/chat", json=payload, headers=auth_headers) as response:
        frames = _read_frames(response)
    texts = [frame for frame in frames if frame["event"] == "text"]
    assert texts
    assert all(frame["data"]["delta"].strip() for frame in texts)