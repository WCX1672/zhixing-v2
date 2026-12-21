from __future__ import annotations

import hashlib
from datetime import datetime, timedelta, timezone
from typing import Any

import jwt

from app.core.config import settings


class AuthError(Exception):
    """租户 Token 校验失败。"""


def hash_secret(secret: str) -> str:
    return hashlib.sha256(secret.encode("utf-8")).hexdigest()


def create_token(app_id: int, app_key: str) -> tuple[str, int]:
    ttl_hours = settings.agent_jwt_ttl_hours
    now = datetime.now(timezone.utc)
    payload = {
        "sub": str(app_id),
        "app_key": app_key,
        "iat": now,
        "exp": now + timedelta(hours=ttl_hours),
    }
    token = jwt.encode(payload, settings.agent_jwt_secret, algorithm="HS256")
    return token, ttl_hours


def decode_token(token: str) -> dict[str, Any]:
    try:
        return jwt.decode(token, settings.agent_jwt_secret, algorithms=["HS256"])
    except jwt.ExpiredSignatureError as exc:
        raise AuthError("token expired") from exc
    except jwt.PyJWTError as exc:
        raise AuthError("invalid token") from exc