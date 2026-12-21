"""工具注册表：Agent 通过它访问业务系统，替换实现不影响编排。

每次调用都会写一条审计（谁/会话/工具/耗时/状态），并打点到 /ops/metrics。
审计失败不影响工具执行：治理是为业务服务的，不能反过来拖业务。
"""

from __future__ import annotations

import json
import logging
import time
from dataclasses import dataclass
from typing import Any, Awaitable, Callable

from app.core.metrics import metrics
from app.db import repo

logger = logging.getLogger(__name__)

_PARAMS_MAX_CHARS = 300


class ToolError(Exception):
    """工具执行失败（网络、业务错误等）。"""


@dataclass(frozen=True)
class ToolContext:
    user_token: str = ""
    trace_id: str = "-"
    session_id: str = ""
    user_id: int = 0


Handler = Callable[..., Awaitable[Any]]


@dataclass(frozen=True)
class Tool:
    name: str
    description: str
    handler: Handler


class ToolRegistry:
    def __init__(self) -> None:
        self._tools: dict[str, Tool] = {}

    def register(self, tool: Tool) -> None:
        self._tools[tool.name] = tool

    def names(self) -> list[str]:
        return sorted(self._tools)

    def describe(self) -> list[dict[str, str]]:
        return [
            {"name": tool.name, "description": tool.description}
            for tool in self._tools.values()
        ]

    async def call(self, name: str, ctx: ToolContext, **kwargs: Any) -> Any:
        tool = self._tools.get(name)
        if tool is None:
            raise ToolError(f"未注册的工具: {name}")
        started = time.perf_counter()
        try:
            result = await tool.handler(ctx, **kwargs)
        except ToolError as exc:
            await self._record(ctx, name, kwargs, "ERROR", started, str(exc) or "工具执行失败")
            raise
        except Exception as exc:  # 网络/序列化异常统一转换为工具错误
            # 部分异常（如 httpx.ConnectError）的 str() 为空，用类名兜底，避免审计里出现空消息
            reason = str(exc) or exc.__class__.__name__
            await self._record(ctx, name, kwargs, "ERROR", started, reason)
            raise ToolError(f"{name} 执行失败: {reason}") from exc
        await self._record(ctx, name, kwargs, "OK", started, None)
        return result

    async def _record(
        self,
        ctx: ToolContext,
        name: str,
        params: dict[str, Any],
        status: str,
        started: float,
        message: str | None,
    ) -> None:
        duration_ms = int((time.perf_counter() - started) * 1000)
        metrics.inc("tool_calls_total", tool=name, status=status)
        metrics.observe("tool_call_duration_ms", duration_ms, tool=name)
        if not ctx.session_id:
            return
        try:
            await repo.insert_audit(
                trace_id=ctx.trace_id,
                session_id=ctx.session_id,
                user_id=ctx.user_id,
                tool=name,
                params=_compact(params),
                status=status,
                duration_ms=duration_ms,
                message=message,
            )
        except Exception:  # 审计是旁路，不允许影响工具结果
            logger.warning("审计写入失败 tool=%s", name, exc_info=True)


def _compact(params: dict[str, Any]) -> str:
    try:
        text = json.dumps(params, ensure_ascii=False, default=str)
    except Exception:
        text = str(params)
    return text[:_PARAMS_MAX_CHARS]


registry = ToolRegistry()


def tool(name: str, description: str) -> Callable[[Handler], Handler]:
    def decorator(handler: Handler) -> Handler:
        registry.register(Tool(name=name, description=description, handler=handler))
        return handler

    return decorator