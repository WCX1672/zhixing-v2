from __future__ import annotations

import aiosqlite

from app.core.config import settings
from app.core.security import hash_secret

SCHEMA = """
CREATE TABLE IF NOT EXISTS app_info (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    app_key         TEXT NOT NULL UNIQUE,
    app_secret_hash TEXT NOT NULL,
    name            TEXT NOT NULL,
    create_time     TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS chat_session (
    id          TEXT PRIMARY KEY,
    app_id      INTEGER NOT NULL,
    user_id     INTEGER NOT NULL,
    agent_id    INTEGER NOT NULL,
    title       TEXT,
    create_time TEXT NOT NULL DEFAULT (datetime('now')),
    update_time TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_session_owner ON chat_session(app_id, user_id, agent_id);

CREATE TABLE IF NOT EXISTS tool_audit (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    trace_id    TEXT NOT NULL,
    session_id  TEXT NOT NULL,
    user_id     INTEGER NOT NULL,
    tool        TEXT NOT NULL,
    params      TEXT,
    status      TEXT NOT NULL,
    duration_ms INTEGER NOT NULL,
    message     TEXT,
    create_time TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_audit_session ON tool_audit(session_id, id);
"""


def connect() -> aiosqlite.Connection:
    settings.db_path.parent.mkdir(parents=True, exist_ok=True)
    return aiosqlite.connect(settings.db_path)


async def init_db() -> None:
    """建表并预置一个租户（知行课堂 Web 端）。

    按 app_key 判断是否已存在：改了配置里的 app_key 后重启即可自动建租户，
    不需要删库，也不会影响已有库里的历史会话。
    """
    async with connect() as db:
        await db.executescript(SCHEMA)
        async with db.execute(
            "SELECT COUNT(1) FROM app_info WHERE app_key = ?", (settings.agent_app_key,)
        ) as cursor:
            row = await cursor.fetchone()
        if row and row[0] == 0:
            await db.execute(
                "INSERT INTO app_info(app_key, app_secret_hash, name) VALUES (?, ?, ?)",
                (settings.agent_app_key, hash_secret(settings.agent_app_secret), "知行课堂 Web"),
            )
        await db.commit()