"""对话接口：SSE 流式输出。"""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, HTTPException
from fastapi.responses import StreamingResponse

from app.agents import get_agent
from app.api.deps import require_app
from app.core.logging import current_trace_id
from app.core.metrics import metrics
from app.db import repo
from app.schemas.chat import ChatRequest, StopRequest
from app.schemas.events import EventStream

router = APIRouter(tags=["chat"])

_SSE_HEADERS = {
    "Cache-Control": "no-cache",
    "Connection": "keep-alive",
    "X-Accel-Buffering": "no",
}


@router.post("/chat")
async def chat(req: ChatRequest, app: dict[str, Any] = Depends(require_app)) -> StreamingResponse:
    agent = get_agent(req.agentId)
    if agent is None:
        raise HTTPException(status_code=404, detail=f"智能体不存在: {req.agentId}")

    session = await repo.get_session(req.sessionId)
    if session is None or int(session["app_id"]) != int(app["app_id"]) or int(session["user_id"]) != req.userId:
        raise HTTPException(status_code=404, detail="会话不存在")

    if not session["title"] or session["title"] == "新对话":
        await repo.rename_session(req.sessionId, req.question[:20])

    trace_id = current_trace_id()
    events = EventStream(trace_id)
    metrics.inc("chat_requests_total", agent=str(req.agentId))

    async def generator():
        try:
            async for chunk in agent.stream(
                question=req.question,
                session_id=req.sessionId,
                user_token=req.userToken,
                trace_id=trace_id,
                user_id=req.userId,
            ):
                metrics.inc("sse_frames_total", event=chunk.kind)
                if chunk.kind == "text":
                    yield events.text(str(chunk.data.get("delta", "")))
                elif chunk.kind == "tool_result":
                    yield events.tool_result(chunk.data.get("name", ""), chunk.data.get("result"))
                elif chunk.kind == "error":
                    yield events.error(
                        str(chunk.data.get("code", "AGENT_ERROR")),
                        str(chunk.data.get("message", "")),
                    )
                elif chunk.kind == "done":
                    yield events.done(
                        str(chunk.data.get("reason", "complete")),
                        chunk.data.get("intent"),
                    )
            await repo.touch_session(req.sessionId)
        except Exception as exc:  # 兜底，避免连接悬挂
            metrics.inc("chat_errors_total", agent=str(req.agentId))
            yield events.error("AGENT_ERROR", str(exc))

    return StreamingResponse(generator(), media_type="text/event-stream", headers=_SSE_HEADERS)


@router.post("/chat/stop")
async def stop(req: StopRequest, app: dict[str, Any] = Depends(require_app)) -> dict[str, str]:
    agent = get_agent(req.agentId)
    if agent is None:
        raise HTTPException(status_code=404, detail=f"智能体不存在: {req.agentId}")
    agent.stop(req.sessionId)
    return {"status": "ok"}