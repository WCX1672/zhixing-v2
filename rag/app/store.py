"""SQLite FTS5 索引 + 混合检索（关键词 + 哈希向量 + RRF 融合 + 轻量重排）。

中文没有空格，FTS5 的 unicode61 分词器会把整句话当一个词，所以入库前先做二元切分
（"线程安全" -> "线程 程安 安全"），查询时同样切分。这样不引入 jieba 也能有可用的召回。
"""

from __future__ import annotations

import hashlib
import sqlite3
from pathlib import Path
from typing import Any, Iterable

from app.chunker import Chunk, split_markdown
from app.text import clean_query, tokenize, tokens_of
from app.vector import cosine, dumps, embed, loads

_SCHEMA = """
CREATE TABLE IF NOT EXISTS doc (
    doc_id    TEXT PRIMARY KEY,
    title     TEXT NOT NULL,
    source    TEXT NOT NULL,
    hash      TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS chunk (
    id        INTEGER PRIMARY KEY,
    doc_id    TEXT NOT NULL,
    title     TEXT NOT NULL,
    source    TEXT NOT NULL,
    seq       INTEGER NOT NULL,
    content   TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS chunk_vec (
    chunk_id  INTEGER PRIMARY KEY,
    vec       TEXT NOT NULL
);
CREATE VIRTUAL TABLE IF NOT EXISTS chunk_fts USING fts5(tokens, tokenize='unicode61');
"""

RRF_K = 60
# 融合权重：名次信号为主，字面覆盖与标题命中做微调（对应「重排」）
WEIGHT_RRF = 0.55
WEIGHT_COVERAGE = 0.30
WEIGHT_TITLE = 0.15
# 哈希向量只有「字面相近」能力，低于该阈值视为哈希碰撞噪声，不给召回资格
VECTOR_MIN_SIMILARITY = 0.2


def _match_expression(query: str) -> str:
    tokens = tokenize(clean_query(query)).split()
    if not tokens:
        return ""
    # 用 OR 保证宽召回，排序交给 bm25
    return " OR ".join(f'"{token}"' for token in tokens[:32])


class RagStore:
    def __init__(self, db_path: Path, docs_dir: Path) -> None:
        self.db_path = db_path
        self.docs_dir = docs_dir
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._conn = sqlite3.connect(self.db_path, check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._conn.executescript(_SCHEMA)
        self._conn.commit()

    def close(self) -> None:
        self._conn.close()

    def stats(self) -> dict[str, int]:
        docs = self._conn.execute("SELECT COUNT(*) AS n FROM doc").fetchone()["n"]
        chunks = self._conn.execute("SELECT COUNT(*) AS n FROM chunk").fetchone()["n"]
        return {"docs": docs, "chunks": chunks}

    def ensure_index(self, force: bool = False) -> dict[str, int]:
        """按文件内容哈希增量重建：文件没改就不重复切分。"""
        files = sorted(self.docs_dir.glob("**/*.md"))
        known = {row["doc_id"]: row["hash"] for row in self._conn.execute("SELECT doc_id, hash FROM doc")}
        for path in files:
            text = path.read_text(encoding="utf-8")
            digest = hashlib.sha1(text.encode("utf-8")).hexdigest()
            doc_id = str(path.relative_to(self.docs_dir)).replace("\\", "/")
            if not force and known.get(doc_id) == digest:
                continue
            self._index_document(doc_id, path, text, digest)
        return self.stats()

    def search(self, query: str, top_k: int = 3, mode: str = "hybrid") -> list[dict[str, Any]]:
        """mode: hybrid（默认）/ keyword（仅 FTS5）/ vector（仅向量）。"""
        limit = max(top_k * 4, 10)
        keyword_hits = self._keyword_search(query, limit)
        if mode == "keyword":
            return [{**hit, "score": hit.pop("bm25"), "match": "keyword"} for hit in keyword_hits[:top_k]]
        vector_hits = self._vector_search(query, limit)
        if mode == "vector":
            return vector_hits[:top_k]
        return self._fuse(query, keyword_hits, vector_hits, top_k)

    # ------------------------------------------------------------------ 召回

    def _keyword_search(self, query: str, limit: int) -> list[dict[str, Any]]:
        expression = _match_expression(query)
        if not expression:
            return []
        rows = self._conn.execute(
            """
            SELECT c.id, c.title, c.source, c.seq, c.content, bm25(chunk_fts) AS rank
            FROM chunk_fts
            JOIN chunk c ON c.id = chunk_fts.rowid
            WHERE chunk_fts MATCH ?
            ORDER BY rank
            LIMIT ?
            """,
            (expression, limit),
        ).fetchall()
        return [
            {
                "id": row["id"],
                "title": row["title"],
                "source": row["source"],
                "seq": row["seq"],
                "content": row["content"],
                # bm25 越小越相关，取负号让分数「越大越好」
                "bm25": round(-float(row["rank"]), 4),
            }
            for row in rows
        ]

    def _vector_search(self, query: str, limit: int) -> list[dict[str, Any]]:
        query_vec = embed(clean_query(query))
        if not any(query_vec):
            return []
        rows = self._conn.execute(
            """
            SELECT c.id, c.title, c.source, c.seq, c.content, v.vec
            FROM chunk_vec v
            JOIN chunk c ON c.id = v.chunk_id
            """
        ).fetchall()
        scored: list[tuple[float, sqlite3.Row]] = []
        for row in rows:
            score = cosine(query_vec, loads(row["vec"]))
            if score >= VECTOR_MIN_SIMILARITY:
                scored.append((score, row))
        scored.sort(key=lambda item: item[0], reverse=True)
        return [
            {
                "id": row["id"],
                "title": row["title"],
                "source": row["source"],
                "seq": row["seq"],
                "content": row["content"],
                "similarity": round(score, 4),
            }
            for score, row in scored[:limit]
        ]

    # ------------------------------------------------------------------ 融合与重排

    def _fuse(
        self,
        query: str,
        keyword_hits: list[dict[str, Any]],
        vector_hits: list[dict[str, Any]],
        top_k: int,
    ) -> list[dict[str, Any]]:
        query_tokens = set(tokens_of(clean_query(query)))
        candidates: dict[int, dict[str, Any]] = {}
        rrf: dict[int, float] = {}

        for rank, hit in enumerate(keyword_hits, start=1):
            candidates[hit["id"]] = hit
            rrf[hit["id"]] = rrf.get(hit["id"], 0.0) + 1.0 / (RRF_K + rank)
        for rank, hit in enumerate(vector_hits, start=1):
            candidates.setdefault(hit["id"], hit)
            rrf[hit["id"]] = rrf.get(hit["id"], 0.0) + 1.0 / (RRF_K + rank)

        if not candidates:
            return []
        max_rrf = max(rrf.values())

        fused: list[dict[str, Any]] = []
        for chunk_id, hit in candidates.items():
            body_tokens = set(tokens_of(hit["content"]))
            title_tokens = set(tokens_of(hit["title"]))
            coverage = (len(query_tokens & body_tokens) / len(query_tokens)) if query_tokens else 0.0
            title_hit = 1.0 if query_tokens & title_tokens else 0.0
            score = (
                WEIGHT_RRF * (rrf[chunk_id] / max_rrf)
                + WEIGHT_COVERAGE * coverage
                + WEIGHT_TITLE * title_hit
            )
            fused.append(
                {
                    "title": hit["title"],
                    "source": hit["source"],
                    "seq": hit["seq"],
                    "content": hit["content"],
                    "score": round(score, 4),
                    "match": "hybrid",
                    "signals": {
                        "coverage": round(coverage, 3),
                        "titleHit": title_hit,
                        "keyword": bool(hit.get("bm25") is not None),
                        "vector": bool(hit.get("similarity") is not None),
                    },
                }
            )
        fused.sort(key=lambda item: item["score"], reverse=True)
        return fused[:top_k]

    # ------------------------------------------------------------------ 写入

    def documents(self) -> list[dict[str, object]]:
        return [
            {"doc_id": row["doc_id"], "title": row["title"], "source": row["source"]}
            for row in self._conn.execute("SELECT doc_id, title, source FROM doc ORDER BY doc_id")
        ]

    def _index_document(self, doc_id: str, path: Path, text: str, digest: str) -> None:
        title = _title_of(text, path.stem)
        chunks: Iterable[Chunk] = split_markdown(text, title)
        self._delete_document(doc_id)
        self._conn.execute(
            "INSERT INTO doc(doc_id, title, source, hash) VALUES (?, ?, ?, ?)",
            (doc_id, title, doc_id, digest),
        )
        for chunk in chunks:
            cursor = self._conn.execute(
                "INSERT INTO chunk(doc_id, title, source, seq, content) VALUES (?, ?, ?, ?, ?)",
                (doc_id, chunk.title, doc_id, chunk.seq, chunk.content),
            )
            chunk_id = cursor.lastrowid
            self._conn.execute(
                "INSERT INTO chunk_fts(rowid, tokens) VALUES (?, ?)",
                (chunk_id, tokenize(f"{chunk.title} {chunk.content}")),
            )
            self._conn.execute(
                "INSERT INTO chunk_vec(chunk_id, vec) VALUES (?, ?)",
                (chunk_id, dumps(embed(f"{chunk.title} {chunk.content}"))),
            )
        self._conn.commit()

    def _delete_document(self, doc_id: str) -> None:
        ids = [row["id"] for row in self._conn.execute("SELECT id FROM chunk WHERE doc_id = ?", (doc_id,))]
        for chunk_id in ids:
            self._conn.execute("DELETE FROM chunk_fts WHERE rowid = ?", (chunk_id,))
            self._conn.execute("DELETE FROM chunk_vec WHERE chunk_id = ?", (chunk_id,))
        self._conn.execute("DELETE FROM chunk WHERE doc_id = ?", (doc_id,))
        self._conn.execute("DELETE FROM doc WHERE doc_id = ?", (doc_id,))
        self._conn.commit()


def _title_of(text: str, fallback: str) -> str:
    for line in text.splitlines():
        if line.startswith("# "):
            return line[2:].strip()
    return fallback