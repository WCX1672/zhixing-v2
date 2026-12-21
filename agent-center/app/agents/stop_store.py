"""停止标记存储。

单机用进程内实现；多实例部署时换一个实现类（如基于 Redis 的 PUB/SUB + TTL key）即可，
编排层只依赖下面的 Protocol，不需要改。
"""

from __future__ import annotations

import time
from typing import Protocol

STOP_TTL_SECONDS = 120


class StopStore(Protocol):
    """键格式：agent_id:session_id。"""

    def mark(self, key: str) -> None:
        """请求停止当前会话的生成。"""

    def clear(self, key: str) -> None:
        """开始新一轮对话前清除标记。"""

    def is_set(self, key: str) -> bool:
        """生成过程中轮询：是否需要中断。"""


class InMemoryStopStore:
    """进程内实现，带 TTL 自愈，避免停止标记泄漏。"""

    def __init__(self, ttl_seconds: int = STOP_TTL_SECONDS) -> None:
        self._flags: dict[str, float] = {}
        self._ttl = ttl_seconds

    def mark(self, key: str) -> None:
        self._flags[key] = time.time() + self._ttl

    def clear(self, key: str) -> None:
        self._flags.pop(key, None)

    def is_set(self, key: str) -> bool:
        deadline = self._flags.get(key)
        if deadline is None:
            return False
        if deadline < time.time():
            self._flags.pop(key, None)
            return False
        return True


stop_store: StopStore = InMemoryStopStore()