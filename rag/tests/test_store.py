from __future__ import annotations

from pathlib import Path

from app.chunker import split_markdown
from app.store import RagStore
from app.text import tokenize


def _write_docs(tmp_path: Path) -> Path:
    docs = tmp_path / "docs"
    docs.mkdir()
    (docs / "jvm.md").write_text(
        "# JVM 内存结构\n\n"
        "## 堆与栈\n\n"
        "堆是线程共享的，存放对象实例；虚拟机栈是线程私有的，存放栈帧与局部变量表。\n"
        "新生代采用复制算法，老年代采用标记整理算法。\n",
        encoding="utf-8",
    )
    (docs / "mysql.md").write_text(
        "# MySQL 索引\n\n"
        "## 最左前缀\n\n"
        "联合索引只能按最左前缀使用，前导模糊匹配会导致索引失效。\n",
        encoding="utf-8",
    )
    return docs


def test_tokenize_splits_chinese_into_bigrams() -> None:
    tokens = tokenize("线程安全").split()
    assert tokens == ["线程", "程安", "安全"]


def test_split_markdown_by_heading() -> None:
    chunks = split_markdown("# 标题\n\n## 小节\n\n这是一段足够长的正文，用来验证分块逻辑是否按标题切分并保留小节标题。\n",
                           "默认标题")
    assert chunks
    assert chunks[0].title == "小节"
    assert "正文" in chunks[0].content


def test_search_hits_expected_document(tmp_path: Path) -> None:
    docs = _write_docs(tmp_path)
    store = RagStore(tmp_path / "rag.db", docs)
    stats = store.ensure_index()
    assert stats["docs"] == 2
    assert stats["chunks"] >= 2

    hits = store.search("新生代用什么算法", top_k=2)
    assert hits, "应至少命中一条"
    assert hits[0]["source"] == "jvm.md"
    assert "复制算法" in hits[0]["content"]


def test_search_unknown_term_returns_empty(tmp_path: Path) -> None:
    docs = _write_docs(tmp_path)
    store = RagStore(tmp_path / "rag.db", docs)
    store.ensure_index()
    assert store.search("量子纠缠", top_k=3) == []


def test_reindex_is_incremental(tmp_path: Path) -> None:
    docs = _write_docs(tmp_path)
    store = RagStore(tmp_path / "rag.db", docs)
    first = store.ensure_index()
    second = store.ensure_index()
    assert first == second