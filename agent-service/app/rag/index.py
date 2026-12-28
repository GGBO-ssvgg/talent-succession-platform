"""内存向量索引：暴力余弦检索。

为什么不引入向量数据库：当前知识库为千级分块，暴力检索复杂度 O(N·d)，
千级规模下单次查询在百毫秒量级；引入 Milvus/Chroma 需要多一个服务要部署、
要演示时解释，收益不成比例。规模上万后应换 ANN（如 HNSW），
届时只需替换本模块的 search 实现，上层工具与提示词不用动。
"""

from __future__ import annotations

import json
import math
from dataclasses import dataclass
from typing import Any, Iterable


@dataclass(frozen=True)
class Entry:
    chunk_id: int
    doc_id: int
    doc_title: str
    chunk_index: int
    heading: str
    text: str
    vector: tuple[float, ...]
    norm: float


@dataclass(frozen=True)
class Hit:
    doc_title: str
    heading: str
    text: str
    score: float
    chunk_index: int


def _norm(vec: Iterable[float]) -> float:
    total = 0.0
    for v in vec:
        total += v * v
    return math.sqrt(total)


def cosine(a: tuple[float, ...], b: tuple[float, ...], nb: float) -> float:
    """余弦相似度。长度不一致直接返回 0，避免换模型后混算出错误分数。"""
    if len(a) != len(b) or nb == 0.0:
        return 0.0
    dot = 0.0
    for x, y in zip(a, b):
        dot += x * y
    na = _norm(a)
    if na == 0.0:
        return 0.0
    return dot / (na * nb)


class VectorIndex:
    def __init__(self, entries: list[Entry] | None = None) -> None:
        self._entries: list[Entry] = entries or []
        # 维度统计：用于发现"一半 chunk 是旧模型向量"的混存情况
        self._dims: dict[int, int] = {}
        for e in self._entries:
            self._dims[len(e.vector)] = self._dims.get(len(e.vector), 0) + 1

    def __len__(self) -> int:
        return len(self._entries)

    @property
    def dims(self) -> dict[int, int]:
        return dict(self._dims)

    @classmethod
    def from_rows(cls, rows: Iterable[dict[str, Any]]) -> "VectorIndex":
        """由后端 /internal/chunks 的返回构建索引。向量是 JSON 字符串。"""
        entries: list[Entry] = []
        for row in rows:
            raw = row.get("vector") or "[]"
            try:
                vec = tuple(float(x) for x in json.loads(raw))
            except (ValueError, TypeError):
                continue  # 坏数据跳过，不让单个块毁掉整个索引
            if not vec:
                continue
            entries.append(
                Entry(
                    chunk_id=int(row.get("id") or 0),
                    doc_id=int(row.get("docId") or 0),
                    doc_title=str(row.get("docTitle") or ""),
                    chunk_index=int(row.get("chunkIndex") or 0),
                    heading=str(row.get("heading") or ""),
                    text=str(row.get("text") or ""),
                    vector=vec,
                    norm=_norm(vec),
                )
            )
        return cls(entries)

    def search(self, query: tuple[float, ...], top_k: int = 5,
               min_score: float = 0.0) -> list[Hit]:
        scored: list[tuple[float, Entry]] = []
        for e in self._entries:
            score = cosine(query, e.vector, e.norm)
            if score >= min_score:
                scored.append((score, e))
        scored.sort(key=lambda x: x[0], reverse=True)
        return [
            Hit(doc_title=e.doc_title, heading=e.heading, text=e.text,
                score=round(s, 4), chunk_index=e.chunk_index)
            for s, e in scored[:max(1, top_k)]
        ]
