from __future__ import annotations

import json
from pathlib import Path

from app.store import RagStore
from app.text import clean_query

DOCS_DIR = Path(__file__).resolve().parents[1] / "docs"
CASES = json.loads((Path(__file__).resolve().parents[1] / "evals" / "cases.json").read_text(encoding="utf-8"))


def test_clean_query_strips_fillers() -> None:
    assert clean_query("什么是回表？") == "回表"
    assert clean_query("REQUIRES_NEW 和 REQUIRED 的区别") == "REQUIRES_NEW 和 REQUIRED"


def test_hybrid_search_returns_sorted_scores(tmp_path: Path) -> None:
    store = RagStore(tmp_path / "rag.db", DOCS_DIR)
    store.ensure_index()
    hits = store.search("线程池队列满了会触发什么", top_k=3)
    store.close()

    assert hits
    scores = [hit["score"] for hit in hits]
    assert scores == sorted(scores, reverse=True)
    assert all(0 < score <= 1 for score in scores)
    assert hits[0]["match"] == "hybrid"
    assert hits[0]["signals"]["keyword"] or hits[0]["signals"]["vector"]


def test_keyword_and_vector_modes_are_switchable(tmp_path: Path) -> None:
    store = RagStore(tmp_path / "rag.db", DOCS_DIR)
    store.ensure_index()
    keyword = store.search("死锁的四个必要条件", top_k=2, mode="keyword")
    vector = store.search("死锁的四个必要条件", top_k=2, mode="vector")
    store.close()

    assert keyword and keyword[0]["match"] == "keyword"
    assert keyword[0]["source"] == "java-concurrency.md"
    assert vector and vector[0]["source"] == "java-concurrency.md"


def test_retrieval_quality_meets_threshold(tmp_path: Path) -> None:
    """评估闭环：召回质量低于阈值就让 CI 失败，避免改检索把效果改坏。"""
    store = RagStore(tmp_path / "rag.db", DOCS_DIR)
    store.ensure_index()
    reciprocal = 0.0
    for case in CASES:
        sources = [hit["source"] for hit in store.search(case["query"], top_k=3)]
        rank = sources.index(case["expect"]) + 1 if case["expect"] in sources else 0
        reciprocal += 1.0 / rank if rank else 0.0
    store.close()

    mrr = reciprocal / len(CASES)
    assert mrr >= 0.8, f"MRR={mrr:.3f} 低于阈值"