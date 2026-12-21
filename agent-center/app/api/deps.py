"""API 层公共依赖。"""

from __future__ import annotations

from fastapi import Header, HTTPException

from app.core.security import AuthError, decode_token


async def require_app(authorization: str | None = Header(default=None)) -> dict[str, object]:
    if not authorization or not authorization.lower().startswith("bearer "):
        raise HTTPException(status_code=401, detail="缺少 Bearer Token")
    try:
        claims = decode_token(authorization[7:])
    except AuthError as exc:
        raise HTTPException(status_code=401, detail=str(exc)) from exc
    return {"app_id": int(claims["sub"]), "app_key": claims.get("app_key", "")}