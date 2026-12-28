"""中文文档切分：按标题/段落聚合，超长按句断，块间保留重叠。"""

from __future__ import annotations

import re
from dataclasses import dataclass

_HEADING = re.compile(r"^(#{1,6})\s+(.*)$")
_SENTENCE = re.compile(r"[^。！？；\n]+[。！？；]?")


@dataclass
class Chunk:
    index: int
    text: str
    heading: str  # 所属标题，便于回答时给出引用来源


def _blocks(text: str) -> list[tuple[str, str]]:
    """把原文拆成 (当前标题, 段落) 序列；标题本身也作为一个段落保留。"""
    blocks: list[tuple[str, str]] = []
    heading = ""
    buf: list[str] = []

    def flush() -> None:
        nonlocal buf
        body = "\n".join(buf).strip()
        if body:
            blocks.append((heading, body))
        buf = []

    for line in text.splitlines():
        m = _HEADING.match(line.strip())
        if m:
            flush()
            heading = m.group(2).strip()
            blocks.append((heading, heading))
            continue
        if not line.strip():
            flush()
            continue
        buf.append(line)
    flush()
    return blocks


def _split_long(piece: str, max_chars: int) -> list[str]:
    """超过 max_chars 的段落先按中文句号/问号/分号断句，仍超长再硬切。"""
    if len(piece) <= max_chars:
        return [piece]
    parts: list[str] = []
    buf = ""
    for sent in _SENTENCE.findall(piece):
        if not sent:
            continue
        if len(buf) + len(sent) > max_chars and buf:
            parts.append(buf)
            buf = ""
        while len(sent) > max_chars:  # 单句就超长，硬切
            if buf:
                parts.append(buf)
                buf = ""
            parts.append(sent[:max_chars])
            sent = sent[max_chars:]
        buf += sent
    if buf:
        parts.append(buf)
    return [p for p in (x.strip() for x in parts) if p]


def split_text(text: str, max_chars: int = 400, overlap: int = 50) -> list[Chunk]:
    """切分入口。max_chars 为单块目标上限，overlap 为相邻块重叠字符数。"""
    if max_chars <= 0:
        raise ValueError("max_chars must be positive")
    overlap = max(0, min(overlap, max_chars // 2))

    raw: list[str] = []
    headings: list[str] = []
    buf = ""
    heading = ""

    def flush() -> None:
        nonlocal buf
        body = buf.strip()
        if body:
            raw.append(body)
            headings.append(heading)
        buf = ""

    for head, para in _blocks(text):
        # 新标题块：先把属于上一节的缓冲冲掉，再更新标题，避免标题归属错位
        if head and para == head and buf:
            flush()
        if head:
            heading = head
        for seg in _split_long(para, max_chars):
            candidate = f"{buf}\n{seg}" if buf else seg
            if buf and len(candidate) > max_chars:
                flush()
                tail = raw[-1][-overlap:] if (overlap and raw) else ""
                buf = f"{tail}\n{seg}" if tail else seg
            else:
                buf = candidate
    flush()

    chunks: list[Chunk] = []
    for i, body in enumerate(raw):
        head = headings[i]
        text_out = body if (not head or body.startswith(head)) else f"{head}\n{body}"
        chunks.append(Chunk(index=i, text=text_out, heading=head))
    return chunks
