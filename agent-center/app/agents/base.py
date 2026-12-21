"""Agent 抽象：编排、流式事件、会话历史、停止控制。"""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any, AsyncIterator


@dataclass
class AgentChunk:
    """Agent 产出的单个事件，由 API 层转成 SSE 帧。"""

    kind: str  # text | tool_result | done | error
    data: dict[str, Any] = field(default_factory=dict)


class BaseAgent(ABC):
    @abstractmethod
    def id(self) -> int:
        """智能体编号，对应业务侧 agentId。"""

    @abstractmethod
    def title(self) -> str:
        """展示名称。"""

    @abstractmethod
    async def start(self) -> None:
        """启动时初始化（编译图、准备记忆）。"""

    @abstractmethod
    async def close(self) -> None:
        """释放资源。"""

    @abstractmethod
    def stream(
        self, *, question: str, session_id: str, user_token: str, trace_id: str, user_id: int = 0
    ) -> AsyncIterator[AgentChunk]:
        """执行一次对话，按事件流式返回。"""

    @abstractmethod
    async def history(self, session_id: str) -> list[dict[str, Any]]:
        """从会话记忆中恢复消息列表。"""

    @abstractmethod
    async def delete(self, session_id: str) -> None:
        """删除会话记忆。"""

    @abstractmethod
    def stop(self, session_id: str) -> None:
        """请求停止某个会话的生成。"""


def agent_key(agent_id: int, session_id: str) -> str:
    return f"{agent_id}:{session_id}"