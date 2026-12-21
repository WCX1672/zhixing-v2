"""RAG 检索服务入口。只做一件事：给 AI 中台提供带出处的资料片段。"""

from __future__ import annotations

import logging
import os
from contextlib import asynccontextmanager
from pathlib import Path
from typing import AsyncIterator

from fastapi import FastAPI, Query

from app.store import RagStore

_BASE = Path(__file__).resolve().parent.parent
DOCS_DIR = Path(os.getenv("RAG_DOCS_DIR", str(_BASE / "docs")))
DB_PATH = Path(os.getenv("RAG_DB_PATH", str(_BASE / "data" / "rag.db")))

logger = logging.getLogger(__name__)
store: RagStore | None = None


@asynccontextmanager
async def lifespan(_: FastAPI) -> AsyncIterator[None]:
    global store
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s - %(message)s")
    store = RagStore(DB_PATH, DOCS_DIR)
    stats = store.ensure_index()
    logger.info("知识库索引就绪：%s", stats)
    yield
    store.close()
    store = None


app = FastAPI(title="知行课堂 RAG 检索服务", version="2.0.0", lifespan=lifespan)


def _store() -> RagStore:
    if store is None:
        raise RuntimeError("索引未初始化")
    return store


@app.get("/health", tags=["ops"])
async def health() -> dict[str, object]:
    return {"status": "UP", **_store().stats()}


@app.get("/search", tags=["rag"])
async def search(
    q: str = Query(..., min_length=1, description="检索问题"),
    topK: int = Query(3, ge=1, le=20),
    mode: str = Query("hybrid", pattern="^(hybrid|keyword|vector)$", description="检索模式"),
) -> dict[str, object]:
    hits = _store().search(q, topK, mode=mode)
    return {"query": q, "mode": mode, "total": len(hits), "hits": hits}


@app.get("/documents", tags=["rag"])
async def documents() -> list[dict[str, object]]:
    return _store().documents()


@app.post("/reindex", tags=["ops"])
async def reindex() -> dict[str, int]:
    return _store().ensure_index(force=True)


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("app.main:app", host="0.0.0.0", port=int(os.getenv("RAG_PORT", "8091")))