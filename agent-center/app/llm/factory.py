from __future__ import annotations

from functools import lru_cache

from app.core.config import settings
from app.llm.base import ChatLLM


@lru_cache
def get_llm() -> ChatLLM:
    provider = settings.llm_provider.lower()
    if provider == "openai":
        from app.llm.openai import OpenAILLM

        return OpenAILLM()
    if provider != "mock":
        raise RuntimeError(f"未知的 LLM_PROVIDER: {provider}（可选 mock / openai）")
    from app.llm.mock import MockLLM

    return MockLLM()