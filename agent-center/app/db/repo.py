"""数据访问层：app_info（租户）与 chat_session（会话元数据）。"""

from __future__ import annotations

from typing import Any

from app.db.database import connect


async def get_app_by_key(app_key: str) -> dict[str, Any] | None:
    async with connect() as db:
        db.row_factory = _row_factory
        async with db.execute("SELECT * FROM app_info WHERE app_key = ?", (app_key,)) as cursor:
            return await cursor.fetchone()


async def create_session(
    session_id: str, app_id: int, user_id: int, agent_id: int, title: str | None = None
) -> dict[str, Any]:
    async with connect() as db:
        await db.execute(
            "INSERT INTO chat_session(id, app_id, user_id, agent_id, title) VALUES (?, ?, ?, ?, ?)",
            (session_id, app_id, user_id, agent_id, title or "新对话"),
        )
        await db.commit()
    return await get_session(session_id)  # type: ignore[return-value]


async def get_session(session_id: str) -> dict[str, Any] | None:
    async with connect() as db:
        db.row_factory = _row_factory
        async with db.execute("SELECT * FROM chat_session WHERE id = ?", (session_id,)) as cursor:
            return await cursor.fetchone()


async def list_sessions(app_id: int, user_id: int, agent_id: int) -> list[dict[str, Any]]:
    async with connect() as db:
        db.row_factory = _row_factory
        async with db.execute(
            "SELECT * FROM chat_session WHERE app_id = ? AND user_id = ? AND agent_id = ? "
            "ORDER BY update_time DESC LIMIT 50",
            (app_id, user_id, agent_id),
        ) as cursor:
            return list(await cursor.fetchall())


async def rename_session(session_id: str, title: str) -> None:
    async with connect() as db:
        await db.execute(
            "UPDATE chat_session SET title = ?, update_time = datetime('now') WHERE id = ?",
            (title, session_id),
        )
        await db.commit()


async def touch_session(session_id: str) -> None:
    async with connect() as db:
        await db.execute(
            "UPDATE chat_session SET update_time = datetime('now') WHERE id = ?", (session_id,)
        )
        await db.commit()


async def delete_session(session_id: str) -> None:
    async with connect() as db:
        await db.execute("DELETE FROM chat_session WHERE id = ?", (session_id,))
        await db.commit()


def _row_factory(cursor: Any, row: tuple[Any, ...]) -> dict[str, Any]:
    return {column[0]: row[index] for index, column in enumerate(cursor.description)}


async def insert_audit(
    *,
    trace_id: str,
    session_id: str,
    user_id: int,
    tool: str,
    params: str,
    status: str,
    duration_ms: int,
    message: str | None,
) -> None:
    """工具调用审计：谁、在哪个会话、调了什么、花了多久、成功与否。"""
    async with connect() as db:
        await db.execute(
            "INSERT INTO tool_audit(trace_id, session_id, user_id, tool, params, status, duration_ms, message)"
            " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            (trace_id, session_id, user_id, tool, params, status, duration_ms, message),
        )
        await db.commit()


async def list_audit(limit: int = 20) -> list[dict[str, Any]]:
    async with connect() as db:
        db.row_factory = _row_factory
        async with db.execute(
            "SELECT * FROM tool_audit ORDER BY id DESC LIMIT ?", (limit,)
        ) as cursor:
            return list(await cursor.fetchall())