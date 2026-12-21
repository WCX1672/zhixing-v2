"""运行时资源：会话记忆（LangGraph checkpointer）与停止标记。"""

from __future__ import annotations

from contextlib import AsyncExitStack

from langgraph.checkpoint.sqlite.aio import AsyncSqliteSaver

from app.core.config import settings
from app.core.logging import current_trace_id


class CheckpointHolder:
    """持有 AsyncSqliteSaver 的上下文，保证整个进程生命周期内可用。"""

    def __init__(self) -> None:
        self._stack = AsyncExitStack()
        self.saver: AsyncSqliteSaver | None = None

    async def open(self) -> None:
        settings.checkpoint_path.parent.mkdir(parents=True, exist_ok=True)
        self.saver = await self._stack.enter_async_context(
            AsyncSqliteSaver.from_conn_string(str(settings.checkpoint_path))
        )
        await self.saver.setup()
        _ = current_trace_id()

    async def close(self) -> None:
        await self._stack.aclose()
        self.saver = None


checkpoint_holder = CheckpointHolder()