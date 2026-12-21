"""Mock 实现：无 API Key 时也能跑通完整链路（CI / 本地开发）。"""

from __future__ import annotations

import asyncio
import re
from typing import AsyncIterator

_PROGRESS_HINTS = ("进度", "学到哪", "学了", "我的课", "学习情况")
_COUPON_HINTS = ("优惠券", "领券", "券", "折扣", "优惠")
_RANKING_HINTS = ("排行榜", "榜单", "排名", "第几名", "榜上")
_POINTS_HINTS = ("积分", "得分", "成长值")
_BUY_HINTS = ("购买", "下单", "报名", "付款", "支付", "买")
_RECOMMEND_HINTS = ("推荐", "适合", "学什么", "哪门", "零基础", "入门", "进阶")
_CONSULT_HINTS = ("价格", "多少钱", "课时", "多少节", "介绍")
_KNOWLEDGE_HINTS = ("区别", "原理", "为什么", "如何", "怎么", "是什么", "面试", "复杂度", "线程")

_CHUNK_SIZE = 6


class MockLLM:
    """规则 + 模板。用于本地与测试，不代表真实模型能力。"""

    name = "mock"

    async def classify_intent(self, question: str) -> str:
        text = question.strip()
        if any(hint in text for hint in _PROGRESS_HINTS):
            return "PROGRESS"
        if any(hint in text for hint in _RANKING_HINTS):
            return "RANKING"
        if any(hint in text for hint in _POINTS_HINTS):
            return "POINTS"
        if any(hint in text for hint in _COUPON_HINTS):
            return "COUPON"
        if any(hint in text for hint in _BUY_HINTS):
            return "BUY"
        if any(hint in text for hint in _RECOMMEND_HINTS):
            return "RECOMMEND"
        if any(hint in text for hint in _CONSULT_HINTS):
            return "CONSULT"
        if any(hint in text for hint in _KNOWLEDGE_HINTS) or text.endswith("?"):
            return "KNOWLEDGE"
        return "UNKNOWN"

    async def stream_answer(self, *, question: str, intent: str, context: str) -> AsyncIterator[str]:
        answer = self._compose(question, intent, context)
        for index in range(0, len(answer), _CHUNK_SIZE):
            await asyncio.sleep(0)
            yield answer[index : index + _CHUNK_SIZE]

    def _compose(self, question: str, intent: str, context: str) -> str:
        if intent == "PROGRESS":
            if not context:
                return "你还没有学习记录。先从推荐课程里挑一门开始，学完第一节我就能帮你统计进度。"
            return f"这是你当前的学习进度：\n\n{context}\n\n需要我按「先补哪门」帮你排个顺序吗？"
        if intent == "POINTS":
            if not context:
                return "还没有积分记录。学完一节课加 5 分，下单成功加 100 分，先去学一节试试。"
            return f"这是你的积分情况：\n\n{context}\n\n积分来自学习和下单，排行榜上也能看到自己的位置。"
        if intent == "RANKING":
            if not context:
                return "榜单暂时还没有数据。学完课程拿到积分后就能上榜。"
            return f"这是当前的积分排行榜：\n\n{context}\n\n想冲榜的话，先把手上的课程学完最快。"
        if intent == "COUPON":
            if not context:
                return "你现在还没有优惠券。可以说「帮我领一张券」，我先把能领的券领到手，下单时自动抵扣。"
            return f"这是你当前的优惠券情况：\n\n{context}\n\n下单时我会自动选优惠最大的一张，你确认支付前都能看到抵扣金额。"
        if intent == "BUY":
            if not context:
                return "还没锁定要下单的课程。告诉我想报的课程名，我先帮你预下单（不会直接扣费）。"
            return (
                f"已为你预下单，这一单还没有支付：\n\n{context}\n\n"
                "确认无误请回复「确认支付」，我再提交订单；不想买可以直接忽略，订单到期自动失效。"
            )
        if intent == "CONFIRM":
            if not context:
                return "这笔订单没有提交成功，可能是超时或已支付。你可以说「我的订单」或重新下单。"
            return f"下单完成：\n\n{context}\n\n课程已加入「我的学习」，现在可以开始第一节课了。"
        if intent == "RECOMMEND":
            if not context:
                return "暂时没有检索到匹配课程。你可以告诉我目标岗位、基础和可投入时间，我再帮你筛一遍。"
            return f"根据你的描述，我筛选了课程库，比较匹配的有：\n\n{context}\n\n需要我按课时或价格再排一下序吗？"
        if intent == "CONSULT":
            if not context:
                return "这门课的信息我暂时没查到。你可以给我课程名称，我再确认大纲、课时和价格。"
            return f"这是课程库里的详细信息：\n\n{context}\n\n如果决定报名，我可以在确认后帮你预下单。"
        if intent == "KNOWLEDGE":
            if context:
                return f"根据知识库检索结果，可以这样回答：\n\n{context}\n\n如果愿意，我可以按这份资料帮你排一个学习顺序。"
            topic = re.sub(r"[？?。！!]", "", question)[:40]
            return (
                f"关于「{topic}」，这次先按通用知识回答：\n\n"
                "1. 先明确概念边界，避免把相似术语混用；\n"
                "2. 再看它在实际工程里的典型用法与代价；\n"
                "3. 最后用一个小例子验证理解。\n\n"
                "（当前未检索到知识库资料，接入后会给出来源出处。）"
            )
        return "我是知行课堂的 AI 助手，可以帮你推荐课程、查学习进度、介绍课程详情并完成报名，也能解答学习中的技术问题。你想先了解哪一个？"