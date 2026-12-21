"""会话管理：会话元数据在 SQLite，消息记忆在 LangGraph checkpointer。"""

from __future__ import annotations

import uuid
from typing import Any

from fastapi import APIRouter, Depends, HTTPException, Query

from app.api.deps import require_app
from app.agents import get_agent
from app.db import repo
from app.schemas.chat import MessageView, SessionCreateRequest, SessionView

router = APIRouter(tags=["session"])


@router.post("/session", response_model=SessionView)
async def create_session(
    req: SessionCreateRequest, app: dict[str, Any] = Depends(require_app)
) -> SessionView:
    agent = get_agent(req.agentId)
    if agent is None:
        raise HTTPException(status_code=404, detail=f"智能体不存在: {req.agentId}")
    session_id = uuid.uuid4().hex
    row = await repo.create_session(session_id, int(app["app_id"]), req.userId, req.agentId, req.title)
    return _to_view(row)


@router.get("/session/history", response_model=list[SessionView])
async def list_sessions(
    agentId: int = Query(default=1001),
    userId: int = Query(default=0),
    app: dict[str, Any] = Depends(require_app),
) -> list[SessionView]:
    rows = await repo.list_sessions(int(app["app_id"]), userId, agentId)
    return [_to_view(row) for row in rows]


@router.get("/session/{session_id}", response_model=list[MessageView])
async def session_messages(
    session_id: str, userId: int = Query(default=0), app: dict[str, Any] = Depends(require_app)
) -> list[MessageView]:
    row = await _require_owned(session_id, int(app["app_id"]), userId)
    agent = get_agent(int(row["agent_id"]))
    if agent is None:
        return []
    return [MessageView(**message) for message in await agent.history(session_id)]


@router.delete("/session/{session_id}")
async def delete_session(
    session_id: str, userId: int = Query(default=0), app: dict[str, Any] = Depends(require_app)
) -> dict[str, str]:
    row = await _require_owned(session_id, int(app["app_id"]), userId)
    agent = get_agent(int(row["agent_id"]))
    if agent is not None:
        await agent.delete(session_id)
    await repo.delete_session(session_id)
    return {"status": "ok"}


async def _require_owned(session_id: str, app_id: int, user_id: int) -> dict[str, Any]:
    row = await repo.get_session(session_id)
    if row is None or int(row["app_id"]) != app_id or int(row["user_id"]) != user_id:
        raise HTTPException(status_code=404, detail="会话不存在")
    return row


def _to_view(row: dict[str, Any]) -> SessionView:
    return SessionView(
        sessionId=row["id"],
        title=row["title"],
        agentId=int(row["agent_id"]),
        updateTime=str(row["update_time"]),
    )