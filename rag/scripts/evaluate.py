"""检索评估：对 evals/cases.json 计算 Recall@1 / Recall@3 / MRR。

用法：agent-center/.venv/Scripts/python rag/scripts/evaluate.py
退出码非 0 表示低于阈值，可直接用于 CI。
"""

from __future__ import annotations

import json
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from app.store import RagStore  # noqa: E402

MIN_MRR = 0.80
TOP_K = 3


def main() -> int:
    cases = json.loads((ROOT / "evals" / "cases.json").read_text(encoding="utf-8"))
    with tempfile.TemporaryDirectory() as tmp:
        store = RagStore(Path(tmp) / "eval.db", ROOT / "docs")
        stats = store.ensure_index()
        print(f"索引：{stats['docs']} 篇文档 / {stats['chunks']} 个分块\n")

        hit1 = hit3 = 0
        reciprocal = 0.0
        print(f"{'查询':<28}{'期望':<22}{'首位命中':<10}{'名次'}")
        print("-" * 78)
        for case in cases:
            hits = store.search(case["query"], top_k=TOP_K)
            sources = [hit["source"] for hit in hits]
            rank = sources.index(case["expect"]) + 1 if case["expect"] in sources else 0
            hit1 += 1 if rank == 1 else 0
            hit3 += 1 if 0 < rank <= TOP_K else 0
            reciprocal += 1.0 / rank if rank else 0.0
            top = sources[0] if sources else "-"
            print(f"{case['query']:<28}{case['expect']:<22}{top:<10}{rank or '未命中'}")

        total = len(cases)
        recall1 = hit1 / total
        recall3 = hit3 / total
        mrr = reciprocal / total
        print("-" * 78)
        print(f"Recall@1={recall1:.2f}  Recall@{TOP_K}={recall3:.2f}  MRR={mrr:.3f}  阈值 MRR>={MIN_MRR}")
        store.close()
        return 0 if mrr >= MIN_MRR else 1


if __name__ == "__main__":
    sys.exit(main())