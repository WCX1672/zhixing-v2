"""业务接口调用封装：统一透传用户 Token 与链路 ID。"""

from __future__ import annotations

from typing import Any

import httpx

from app.agents.tools.registry import ToolContext, ToolError
from app.core.config import settings
from app.core.logging import current_trace_id


def headers(ctx: ToolContext) -> dict[str, str]:
    result = {"X-Trace-Id": ctx.trace_id or current_trace_id()}
    if ctx.user_token:
        result["Authorization"] = f"Bearer {ctx.user_token}"
    return result


def _unwrap(payload: Any) -> Any:
    if isinstance(payload, dict) and "data" in payload:
        return payload["data"]
    return payload


async def get(path: str, ctx: ToolContext, params: dict[str, Any] | None = None,
              base_url: str | None = None, timeout: float | None = None) -> Any:
    url = f"{(base_url or settings.business_gateway_url).rstrip('/')}{path}"
    async with httpx.AsyncClient(timeout=timeout or settings.tool_timeout) as client:
        response = await client.get(url, params=params, headers=headers(ctx))
    if response.status_code >= 400:
        raise ToolError(f"接口 {path} 返回 {response.status_code}")
    return _unwrap(response.json())


async def post(path: str, ctx: ToolContext, body: dict[str, Any] | None = None,
               base_url: str | None = None, timeout: float | None = None) -> Any:
    url = f"{(base_url or settings.business_gateway_url).rstrip('/')}{path}"
    async with httpx.AsyncClient(timeout=timeout or settings.tool_timeout) as client:
        response = await client.post(url, json=body or {}, headers=headers(ctx))
    if response.status_code >= 400:
        # 业务错误优先透出后端提示（例如「你已购买该课程」）
        try:
            detail = response.json().get("message") or response.text
        except Exception:
            detail = response.text
        raise ToolError(f"{detail or '接口调用失败'}")
    return _unwrap(response.json())