"""轻量指标：进程内计数 + 直方图，按 Prometheus 文本格式输出（零依赖）。

只做「看得见」这一层：谁在调、调了多少次、慢在哪、错了多少。
真正落地生产时把 render() 换成 prometheus_client 即可，采集侧不用改。
"""

from __future__ import annotations

import threading
from collections.abc import Iterable

_BUCKETS: tuple[float, ...] = (50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0)
_PREFIX = "agent_"

Labels = tuple[tuple[str, str], ...]


class Metrics:
    """线程安全的极简指标注册表。"""

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._counters: dict[tuple[str, Labels], float] = {}
        self._histograms: dict[tuple[str, Labels], dict[str, object]] = {}

    def inc(self, name: str, value: float = 1.0, **labels: str) -> None:
        key = (name, tuple(sorted(labels.items())))
        with self._lock:
            self._counters[key] = self._counters.get(key, 0.0) + value

    def observe(self, name: str, value_ms: float, **labels: str) -> None:
        key = (name, tuple(sorted(labels.items())))
        with self._lock:
            entry = self._histograms.setdefault(
                key, {"buckets": [0] * len(_BUCKETS), "sum": 0.0, "count": 0}
            )
            buckets: list[int] = entry["buckets"]  # type: ignore[assignment]
            for index, boundary in enumerate(_BUCKETS):
                if value_ms <= boundary:
                    buckets[index] += 1
            entry["sum"] = float(entry["sum"]) + value_ms  # type: ignore[arg-type]
            entry["count"] = int(entry["count"]) + 1  # type: ignore[arg-type]

    def reset(self) -> None:
        """测试用：清空所有指标。"""
        with self._lock:
            self._counters.clear()
            self._histograms.clear()

    def render(self) -> str:
        with self._lock:
            counters = dict(self._counters)
            histograms = {key: _snapshot(value) for key, value in self._histograms.items()}

        lines: list[str] = []
        for name in sorted({key[0] for key in counters}):
            lines.append(f"# TYPE {_PREFIX}{name} counter")
            for (metric, labels), value in sorted(counters.items()):
                if metric == name:
                    lines.append(f"{_PREFIX}{metric}{_labels(labels)} {_number(value)}")
        for name in sorted({key[0] for key in histograms}):
            lines.append(f"# TYPE {_PREFIX}{name} histogram")
            for (metric, labels), entry in sorted(histograms.items()):
                if metric != name:
                    continue
                for boundary, count in zip(_BUCKETS, entry["buckets"]):
                    lines.append(
                        f"{_PREFIX}{metric}_bucket{_labels(labels, le=_number(boundary))} {count}"
                    )
                lines.append(f"{_PREFIX}{metric}_bucket{_labels(labels, le='+Inf')} {entry['count']}")
                lines.append(f"{_PREFIX}{metric}_sum{_labels(labels)} {_number(entry['sum'])}")
                lines.append(f"{_PREFIX}{metric}_count{_labels(labels)} {entry['count']}")
        return "\n".join(lines) + ("\n" if lines else "")


def _snapshot(entry: dict[str, object]) -> dict[str, object]:
    return {
        "buckets": list(entry["buckets"]),  # type: ignore[arg-type]
        "sum": float(entry["sum"]),  # type: ignore[arg-type]
        "count": int(entry["count"]),  # type: ignore[arg-type]
    }


def _labels(labels: Labels, **extra: str) -> str:
    pairs: Iterable[tuple[str, str]] = (*labels, *sorted(extra.items()))
    if not pairs:
        return ""
    return "{" + ",".join(f'{key}="{value}"' for key, value in pairs) + "}"


def _number(value: float) -> str:
    return str(int(value)) if float(value).is_integer() else f"{value:.1f}"


metrics = Metrics()