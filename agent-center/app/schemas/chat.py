"""请求/响应模型（字段名与 Java 端保持一致，使用 camelCase）。"""

from __future__ import annotations

from pydantic import BaseModel, Field


class AuthRequest(BaseModel):
    app_key: str = Field(min_length=1, max_length=64)
    app_secret: str = Field(min_length=1, max_length=128)


class AuthResponse(BaseModel):
    token: str
    expireHours: int
    appId: int


class ChatRequest(BaseModel):
    question: str = Field(min_length=1, max_length=2000)
    sessionId: str = Field(min_length=1, max_length=64)
    agentId: int = 1001
    userId: int = 0
    userToken: str = Field(default="", description="业务侧 JWT，用于工具回打业务接口")


class StopRequest(BaseModel):
    sessionId: str
    agentId: int = 1001


class SessionCreateRequest(BaseModel):
    agentId: int = 1001
    userId: int = 0
    title: str | None = None


class SessionView(BaseModel):
    sessionId: str
    title: str | None
    agentId: int
    updateTime: str


class MessageView(BaseModel):
    type: str
    content: str
    params: dict = Field(default_factory=dict)