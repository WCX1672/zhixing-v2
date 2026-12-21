from __future__ import annotations

import pytest

from app.llm.mock import MockLLM


@pytest.mark.parametrize(
    ("question", "expected"),
    [
        ("帮我推荐一门适合零基础的课程", "RECOMMEND"),
        ("最近有什么新课推荐吗", "RECOMMEND"),
        ("这门课价格是多少", "CONSULT"),
        ("我想购买这门课", "BUY"),
        ("帮我下单 Java 课程", "BUY"),
        ("我的学习进度怎么样了", "PROGRESS"),
        ("我学到哪了", "PROGRESS"),
        ("我有哪些优惠券", "COUPON"),
        ("帮我领一张优惠券", "COUPON"),
        ("这门课有优惠吗", "COUPON"),
        ("我有多少积分", "POINTS"),
        ("积分明细给我看看", "POINTS"),
        ("积分排行榜第一是谁", "RANKING"),
        ("本周榜单都有谁", "RANKING"),
        ("ArrayList 和 LinkedList 有什么区别", "KNOWLEDGE"),
        ("Spring 事务是怎么实现的", "KNOWLEDGE"),
        ("今天天气不错", "UNKNOWN"),
    ],
)
async def test_classify_intent(question: str, expected: str) -> None:
    assert await MockLLM().classify_intent(question) == expected