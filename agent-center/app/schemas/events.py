"""SSE 事件信封：契约唯一来源见 contracts/sse-event.schema.json。"""

from __future__ import annotations

import json
from typing import Any


class EventStream:
    """把业务事件序列化为 SSE data 帧，并维护 seq / traceId。"""

    def __init__(self, trace_id: str) -> None:
        self.trace_id = trace_id
        self._seq = 0

    def _frame(self, event: str, data: dict[str, Any] | None) -> str:
        self._seq += 1
        payload: dict[str, Any] = {"traceId": self.trace_id, "seq": self._seq, "event": event}
        if data is not None:
            payload["data"] = data
        return f"data: {json.dumps(payload, ensure_ascii=False, default=str)}\n\n"

    def text(self, delta: str) -> str:
        return self._frame("text", {"delta": delta})

    def tool_result(self, name: str, result: Any) -> str:
        return self._frame("tool_result", {"name": name, "result": result})

    def done(self, reason: str = "complete", intent: str | None = None) -> str:
        data: dict[str, Any] = {"reason": reason}
        if intent:
            data["intent"] = intent
        return self._frame("done", data)

    def error(self, code: str, message: str) -> str:
        return self._frame("error", {"code": code, "message": message})