"""知识库工具：调用 RAG 检索服务，返回带出处的片段。"""

from __future__ import annotations

from typing import Any

from app.agents.tools import http
from app.agents.tools.registry import ToolContext, tool
from app.core.config import settings


@tool("search_knowledge", "在课程知识库中做全文检索，返回带出处（文档名/段落）的资料片段")
async def search_knowledge(ctx: ToolContext, query: str, top_k: int = 3) -> Any:
    return await http.get(
        "/search",
        ctx,
        {"q": query, "topK": top_k},
        base_url=settings.rag_base_url,
        timeout=settings.rag_timeout,
    )


def format_knowledge(data: Any) -> str:
    """把检索片段拼成带编号的资料，让模型只能在给定事实内作答。"""
    if not data or not isinstance(data, dict):
        return ""
    hits = data.get("hits") or []
    if not hits:
        return ""
    lines: list[str] = []
    for index, hit in enumerate(hits, start=1):
        title = hit.get("title") or hit.get("source") or "未命名资料"
        lines.append(f"[{index}] {title}\n{hit.get('content', '').strip()}")
    lines.append("出处：" + "、".join(
        f"[{index}] {hit.get('source') or hit.get('title')}" for index, hit in enumerate(hits, start=1)
    ))
    return "\n\n".join(lines)


def sources_of(data: Any) -> list[dict[str, Any]]:
    """给前端/审计用的精简出处列表。"""
    if not data or not isinstance(data, dict):
        return []
    return [
        {
            "title": hit.get("title"),
            "source": hit.get("source"),
            "score": hit.get("score"),
        }
        for hit in (data.get("hits") or [])
    ]