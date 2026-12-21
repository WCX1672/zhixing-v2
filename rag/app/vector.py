"""零依赖向量化：特征哈希（hashing trick）+ L2 归一化。

不引入 embedding 模型，用 token 的哈希桶做稀疏向量，再算余弦相似度。
它捕捉的是「字面相近」，作用是在关键词召回失败时提供第二路候选（同义改写也能靠共享二元组命中），
真正语义级召回留给 P4 接入外部 embedding 服务。
"""

from __future__ import annotations

import hashlib
import json
import math

from app.text import tokens_of

DIM = 512


def embed(text: str) -> list[float]:
    vector = [0.0] * DIM
    tokens = tokens_of(text)
    if not tokens:
        return vector
    counts: dict[int, float] = {}
    for token in tokens:
        bucket = int(hashlib.md5(token.encode("utf-8")).hexdigest(), 16) % DIM
        counts[bucket] = counts.get(bucket, 0.0) + 1.0
    for bucket, count in counts.items():
        # 次线性 TF，避免长文本被高频词主导
        vector[bucket] = 1.0 + math.log(count)
    norm = math.sqrt(sum(value * value for value in vector))
    if norm == 0:
        return vector
    return [value / norm for value in vector]


def cosine(left: list[float], right: list[float]) -> float:
    if len(left) != len(right):
        return 0.0
    return sum(a * b for a, b in zip(left, right))


def dumps(vector: list[float]) -> str:
    return json.dumps([round(value, 6) for value in vector])


def loads(payload: str) -> list[float]:
    return [float(value) for value in json.loads(payload)]