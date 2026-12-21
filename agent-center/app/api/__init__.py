"""API 路由汇总。"""

from app.api.auth import router as auth_router
from app.api.chat import router as chat_router
from app.api.ops import router as ops_router
from app.api.session import router as session_router

__all__ = ["auth_router", "chat_router", "ops_router", "session_router"]