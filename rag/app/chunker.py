"""分块：按标题层级切段，再按长度合并，保证每块自带上下文。"""

from __future__ import annotations

import re
from dataclasses import dataclass

MAX_CHUNK_CHARS = 320
MIN_CHUNK_CHARS = 10

_HEADING = re.compile(r"^(#{1,6})\s+(.*)$")


@dataclass(frozen=True)
class Chunk:
    title: str
    seq: int
    content: str


def split_markdown(text: str, doc_title: str) -> list[Chunk]:
    """把 Markdown 拆成以二级标题为边界的块，过长的段落再按句子切开。"""
    chunks: list[Chunk] = []
    section_title = doc_title
    buffer: list[str] = []

    def flush() -> None:
        body = "\n".join(buffer).strip()
        buffer.clear()
        if len(body) < MIN_CHUNK_CHARS:
            return
        for piece in _split_long(body):
            chunks.append(Chunk(title=section_title, seq=len(chunks), content=piece))

    for raw_line in text.splitlines():
        line = raw_line.rstrip()
        heading = _HEADING.match(line)
        if heading:
            flush()
            section_title = heading.group(2).strip() or doc_title
            continue
        if not line.strip():
            buffer.append("")
            continue
        buffer.append(line)
    flush()
    return chunks


def _split_long(body: str) -> list[str]:
    if len(body) <= MAX_CHUNK_CHARS:
        return [body]
    pieces: list[str] = []
    remaining = body
    while len(remaining) > MAX_CHUNK_CHARS:
        window = remaining[:MAX_CHUNK_CHARS]
        # 尽量在句末断开，避免把一句完整的话劈成两半
        cut = max(window.rfind("。"), window.rfind("；"), window.rfind(". "))
        cut = cut + 1 if cut > MIN_CHUNK_CHARS else MAX_CHUNK_CHARS
        pieces.append(remaining[:cut].strip())
        remaining = remaining[cut:].strip()
    if remaining:
        pieces.append(remaining)
    return pieces