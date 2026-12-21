from __future__ import annotations

import pytest

from app.agents.nodes import extract_keyword


@pytest.mark.parametrize(
    ("question", "expected"),
    [
        ("帮我推荐一门Java课程", "Java"),
        ("推荐适合零基础的课程", "零基础"),
        ("请问有没有 Spring 的课", "Spring"),
        ("这门课多少钱", "这门课多少钱"),
    ],
)
def test_extract_keyword(question: str, expected: str) -> None:
    assert extract_keyword(question) == expected