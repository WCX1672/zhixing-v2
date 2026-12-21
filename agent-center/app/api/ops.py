"""运维接口：指标与审计。指标对外只读，审计需要租户 Token。"""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Query
from fastapi.responses import PlainTextResponse

from app.api.deps import require_app
from app.core.metrics import metrics
from app.db import repo

router = APIRouter(prefix="/ops", tags=["ops"])


@router.get("/metrics", response_class=PlainTextResponse)
async def prometheus_metrics() -> str:
    """Prometheus 文本格式，供采集器拉取（部署在内网，不暴露公网）。"""
    return metrics.render()


@router.get("/audit")
async def audit(
    limit: int = Query(20, ge=1, le=200),
    _: dict[str, Any] = Depends(require_app),
) -> list[dict[str, Any]]:
    return await repo.list_audit(limit)