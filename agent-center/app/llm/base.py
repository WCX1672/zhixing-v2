"""大模型接入层：Provider 可替换（mock / openai 兼容端点）。"""

from __future__ import annotations

from typing import AsyncIterator, Protocol

INTENTS = ("RECOMMEND", "CONSULT", "KNOWLEDGE", "PROGRESS", "COUPON", "POINTS", "RANKING",
           "BUY", "UNKNOWN")


class ChatLLM(Protocol):
    name: str

    async def classify_intent(self, question: str) -> str:
        """把用户问题归到 INTENTS 之一。"""

    def stream_answer(self, *, question: str, intent: str, context: str) -> AsyncIterator[str]:
        """流式产出回答文本。"""