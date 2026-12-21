from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """全部配置来自环境变量 / .env，仓库内不存放任何密钥。"""

    model_config = SettingsConfigDict(
        env_file=(".env", "../.env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "agent-center"
    host: str = "0.0.0.0"
    port: int = 8090

    # 多租户接入：app_key / app_secret -> JWT
    agent_app_key: str = "zhixing-web"
    agent_app_secret: str = "zhixing-web-secret"
    agent_jwt_secret: str = "agent-center-dev-secret-change-me"
    agent_jwt_ttl_hours: int = 24

    # 会话元数据与 LangGraph 记忆
    agent_db_path: str = "./data/agent_center.db"
    agent_checkpoint_db_path: str = "./data/checkpoints.db"

    # 工具回打业务网关
    business_gateway_url: str = "http://localhost:8080"
    tool_timeout: int = 5

    # 知识库（RAG 检索服务）
    rag_base_url: str = "http://localhost:8091"
    rag_timeout: float = 3.0
    rag_top_k: int = 3

    # 大模型
    llm_provider: str = "mock"
    llm_model: str = "qwen3-max"
    llm_api_key: str = ""
    llm_base_url: str = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    llm_temperature: float = 0.7
    llm_timeout: int = 60

    @property
    def db_path(self) -> Path:
        return Path(self.agent_db_path)

    @property
    def checkpoint_path(self) -> Path:
        return Path(self.agent_checkpoint_db_path)


@lru_cache
def get_settings() -> Settings:
    return Settings()


settings = get_settings()