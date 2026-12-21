"""1001 路由智能体：意图识别 → 业务节点 → 流式输出（带会话记忆）。"""

from __future__ import annotations

import logging
from typing import Any, AsyncIterator

from langchain_core.messages import AIMessage, HumanMessage
from langchain_core.runnables import RunnableConfig
from langgraph.graph import END, START, StateGraph

from app.agents.base import AgentChunk, BaseAgent, agent_key
from app.agents.nodes import (
    buy_node,
    confirm_node,
    consult_node,
    coupon_node,
    intent_node,
    knowledge_node,
    points_node,
    progress_node,
    ranking_node,
    recommend_node,
    unknown_node,
)
from app.agents.runtime import checkpoint_holder
from app.agents.state import INTENT_TO_NODE, RouteState
from app.agents.stop_store import stop_store

logger = logging.getLogger(__name__)


class RouterAgent(BaseAgent):
    def __init__(self) -> None:
        self._graph = None

    def id(self) -> int:
        return 1001

    def title(self) -> str:
        return "知行课堂 AI 学习助手"

    async def start(self) -> None:
        if self._graph is not None:
            return
        if checkpoint_holder.saver is None:
            raise RuntimeError("checkpointer 未初始化")
        builder = StateGraph(RouteState)
        builder.add_node("intent", intent_node)
        builder.add_node("recommend", recommend_node)
        builder.add_node("consult", consult_node)
        builder.add_node("knowledge", knowledge_node)
        builder.add_node("progress", progress_node)
        builder.add_node("coupon", coupon_node)
        builder.add_node("points", points_node)
        builder.add_node("ranking", ranking_node)
        builder.add_node("buy", buy_node)
        builder.add_node("confirm", confirm_node)
        builder.add_node("unknown", unknown_node)

        builder.add_edge(START, "intent")
        builder.add_conditional_edges(
            "intent", lambda state: state.get("intent", "UNKNOWN"), INTENT_TO_NODE
        )
        for node in INTENT_TO_NODE.values():
            builder.add_edge(node, END)

        self._graph = builder.compile(checkpointer=checkpoint_holder.saver)

    async def close(self) -> None:
        self._graph = None

    def stop(self, session_id: str) -> None:
        stop_store.mark(agent_key(self.id(), session_id))

    async def stream(
        self, *, question: str, session_id: str, user_token: str, trace_id: str, user_id: int = 0
    ) -> AsyncIterator[AgentChunk]:
        if self._graph is None:
            raise RuntimeError("agent 未初始化")
        key = agent_key(self.id(), session_id)
        stop_store.clear(key)

        config: RunnableConfig = {
            "configurable": {
                "thread_id": session_id,
                "user_token": user_token,
                "trace_id": trace_id,
                "session_id": session_id,
                "user_id": user_id,
            }
        }
        stopped = False
        try:
            async for chunk in self._graph.astream(
                {"messages": [HumanMessage(content=question)]},
                config,
                stream_mode="custom",
            ):
                if stop_store.is_set(key):
                    stopped = True
                    break
                kind = chunk.get("kind")
                if kind == "text" and chunk.get("delta"):
                    yield AgentChunk("text", {"delta": chunk["delta"]})
                elif kind == "tool_result":
                    yield AgentChunk(
                        "tool_result", {"name": chunk.get("name"), "result": chunk.get("result")}
                    )

            snapshot = await self._graph.aget_state(config)
            intent = (snapshot.values or {}).get("intent", "UNKNOWN")
            yield AgentChunk(
                "done", {"reason": "stopped" if stopped else "complete", "intent": intent}
            )
        except Exception as exc:  # 编排异常不打断流，转成 error 事件
            logger.exception("router agent failed")
            yield AgentChunk("error", {"code": "AGENT_ERROR", "message": str(exc)})

    async def history(self, session_id: str) -> list[dict[str, Any]]:
        if self._graph is None:
            return []
        snapshot = await self._graph.aget_state({"configurable": {"thread_id": session_id}})
        messages = (snapshot.values or {}).get("messages", [])
        result: list[dict[str, Any]] = []
        for message in messages:
            if isinstance(message, HumanMessage):
                kind = "USER"
            elif isinstance(message, AIMessage):
                kind = "ASSISTANT"
            else:
                continue
            if message.content:
                result.append({"type": kind, "content": str(message.content), "params": {}})
        return result

    async def delete(self, session_id: str) -> None:
        if checkpoint_holder.saver is not None:
            await checkpoint_holder.saver.adelete_thread(session_id)