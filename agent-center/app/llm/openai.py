"""OpenAI 兼容端点实现（DashScope / vLLM / Ollama 均可）。"""

from __future__ import annotations

from typing import AsyncIterator

from langchain_core.messages import HumanMessage, SystemMessage
from langchain_openai import ChatOpenAI

from app.core.config import settings
from app.core.logging import current_trace_id
from app.llm.base import INTENTS

_INTENT_PROMPT = """你是意图分类器。把用户问题归为以下之一，只输出标签本身：
RECOMMEND —— 想要课程推荐
CONSULT —— 询问课程详情、课时、价格
PROGRESS —— 询问自己的学习进度、已学课程
COUPON —— 询问/领取自己的优惠券、折扣、抵扣
POINTS —— 询问自己的积分余额、积分明细
RANKING —— 询问积分排行榜、排名
BUY —— 明确要购买/报名/下单某门课程
KNOWLEDGE —— 询问技术知识、概念、原理
UNKNOWN —— 其它

用户问题：{question}"""

_ANSWER_PROMPT = """你是知行课堂的 AI 学习助手，回答要简洁、准确、可执行。
当前意图：{intent}
参考资料（可能为空）：
{context}

回答要求：
- 只使用参考资料中的事实描述课程与进度；资料为空时不要编造课程名、价格或进度。
- 涉及知识库内容时保留资料编号，让用户能看到出处。
- 使用中文，必要时分点。"""


class OpenAILLM:
    name = "openai"

    def __init__(self) -> None:
        if not settings.llm_api_key:
            raise RuntimeError("LLM_PROVIDER=openai 时必须配置 LLM_API_KEY")
        self._model = ChatOpenAI(
            model=settings.llm_model,
            api_key=settings.llm_api_key,
            base_url=settings.llm_base_url,
            temperature=settings.llm_temperature,
            timeout=settings.llm_timeout,
        )

    async def classify_intent(self, question: str) -> str:
        response = await self._model.ainvoke(
            [HumanMessage(content=_INTENT_PROMPT.format(question=question))]
        )
        label = str(response.content).strip().upper()
        return label if label in INTENTS else "UNKNOWN"

    async def stream_answer(self, *, question: str, intent: str, context: str) -> AsyncIterator[str]:
        messages = [
            SystemMessage(
                content=_ANSWER_PROMPT.format(intent=intent, context=context or "（无）")
            ),
            HumanMessage(content=question),
        ]
        async for chunk in self._model.astream(messages):
            text = chunk.content
            if text:
                yield str(text)
        _ = current_trace_id()  # 便于日志排查时确认链路