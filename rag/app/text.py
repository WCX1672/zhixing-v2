"""分词：中文二元切分 + 英文/数字整词。

FTS5 的 unicode61 分词器不认识中文词语边界，整句会被当成一个词；
入库与查询都先统一成「二元 token」再用空格连接，零依赖也能有可用召回。
"""

from __future__ import annotations

import re

_WORD = re.compile(r"[a-zA-Z0-9_]+")
_CJK_RUN = re.compile(r"[\u4e00-\u9fff]+")


def tokens_of(text: str) -> list[str]:
    result: list[str] = [word.lower() for word in _WORD.findall(text)]
    for run in _CJK_RUN.findall(text):
        if len(run) == 1:
            result.append(run)
        else:
            result.extend(run[index : index + 2] for index in range(len(run) - 1))
    return result


def tokenize(text: str) -> str:
    return " ".join(tokens_of(text))


# 检索前剥离疑问词与语气词：它们在任何文档里都高频，只会稀释字面覆盖度
_FILLERS = (
    "有什么区别", "什么区别", "什么是", "为什么", "怎么样", "怎么回事", "怎么", "如何",
    "请问", "一下", "一些", "哪些", "是否", "的区别", "区别", "吗", "呢", "？", "?", "。",
)


def clean_query(text: str) -> str:
    result = text
    for filler in _FILLERS:
        result = result.replace(filler, " ")
    return " ".join(result.split())