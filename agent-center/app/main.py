"""AI 中台入口。"""

from __future__ import annotations

import logging
import time
from contextlib import asynccontextmanager
from typing import AsyncIterator

from fastapi import FastAPI, Request

from app.agents import all_agents
from app.agents.runtime import checkpoint_holder
from app.api import auth_router, chat_router, ops_router, session_router
from app.core.config import settings
from app.core.logging import new_trace_id, setup_logging, trace_id_var
from app.core.metrics import metrics
from app.db.database import init_db

logger = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(_: FastAPI) -> AsyncIterator[None]:
    setup_logging()
    logger.info("agent-center 启动：provider=%s", settings.llm_provider)
    await init_db()
    await checkpoint_holder.open()
    for agent in all_agents():
        await agent.start()
    yield
    for agent in all_agents():
        await agent.close()
    await checkpoint_holder.close()
    logger.info("agent-center 已停止")


app = FastAPI(title="知行课堂 AI 中台", version="2.0.0", lifespan=lifespan)


@app.middleware("http")
async def trace_middleware(request: Request, call_next):
    trace_id = request.headers.get("X-Trace-Id") or new_trace_id()
    token = trace_id_var.set(trace_id)
    started = time.perf_counter()
    status = "500"
    try:
        response = await call_next(request)
        status = str(response.status_code)
    finally:
        trace_id_var.reset(token)
        path = _metric_path(request.url.path)
        metrics.inc("http_requests_total", method=request.method, path=path, status=status)
        metrics.observe("http_request_duration_ms", (time.perf_counter() - started) * 1000, path=path)
    response.headers["X-Trace-Id"] = trace_id
    return response


def _metric_path(path: str) -> str:
    """收敛路径标签基数，避免 /session/{id} 生成无穷多时间序列。"""
    return "/session/{id}" if path.startswith("/session/") else path


@app.get("/health", tags=["ops"])
async def health() -> dict[str, object]:
    return {
        "status": "UP",
        "provider": settings.llm_provider,
        "agents": [agent.id() for agent in all_agents()],
    }


app.include_router(auth_router)
app.include_router(session_router)
app.include_router(chat_router)
app.include_router(ops_router)


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("app.main:app", host=settings.host, port=settings.port, reload=False)