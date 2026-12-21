"""租户接入：app_key/app_secret 换取 JWT。"""

from __future__ import annotations

from fastapi import APIRouter, HTTPException

from app.core.security import create_token, hash_secret
from app.db import repo
from app.schemas.chat import AuthRequest, AuthResponse

router = APIRouter(tags=["auth"])


@router.post("/auth/token", response_model=AuthResponse)
async def create_app_token(req: AuthRequest) -> AuthResponse:
    app = await repo.get_app_by_key(req.app_key)
    if app is None or app["app_secret_hash"] != hash_secret(req.app_secret):
        raise HTTPException(status_code=401, detail="app_key 或 app_secret 不正确")
    token, expire_hours = create_token(int(app["id"]), app["app_key"])
    return AuthResponse(token=token, expireHours=expire_hours, appId=int(app["id"]))