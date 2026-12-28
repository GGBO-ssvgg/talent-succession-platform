"""知识库同步与检索。

数据流：
  后端 kb_document（status=0 待向量化）
    → 拉取 → 切分（chunking）→ 向量化（embedding）→ 回写 kb_chunk（status=1）
    → 内存索引（VectorIndex）→ kb_search 工具检索

索引是进程内缓存，带 TTL：文档刚上传时不用重启服务，下一次检索自动重建。
"""

from __future__ import annotations

import asyncio
import logging
import time

import httpx

from ..config import settings
from .chunking import split_text
from .embedding import EmbeddingClient, EmbeddingUnavailable
from .index import Hit, VectorIndex

logger = logging.getLogger(__name__)

# 切分参数：制度类文档以段落为主，400 字约 2~4 段，重叠 50 字保证跨段语义不断裂
CHUNK_MAX_CHARS = 400
CHUNK_OVERLAP = 50


class KnowledgeBase:
    def __init__(self) -> None:
        self._index: VectorIndex | None = None
        self._loaded_at = 0.0
        self._lock = asyncio.Lock()
        self.embedding = EmbeddingClient()

    # ---------- 后端内部接口 ----------

    @staticmethod
    async def _get(path: str) -> object:
        url = settings.backend_base_url.rstrip("/") + path
        async with httpx.AsyncClient(timeout=30.0, trust_env=False) as client:
            resp = await client.get(url, headers={"X-Internal-Token": settings.internal_token})
        body = resp.json()
        if body.get("code") != 0:
            raise RuntimeError(body.get("msg") or f"后端返回 {resp.status_code}")
        return body.get("data")

    @staticmethod
    async def _post(path: str, payload: dict) -> object:
        url = settings.backend_base_url.rstrip("/") + path
        async with httpx.AsyncClient(timeout=60.0, trust_env=False) as client:
            resp = await client.post(
                url, json=payload, headers={"X-Internal-Token": settings.internal_token}
            )
        body = resp.json()
        if body.get("code") != 0:
            raise RuntimeError(body.get("msg") or f"后端返回 {resp.status_code}")
        return body.get("data")

    # ---------- 同步 ----------

    async def sync(self, force_reload: bool = True) -> dict:
        """把待向量化文档全部处理掉。返回处理结果摘要，失败不会中断其他文档。"""
        docs = await self._get("/api/v1/system/kb/internal/pending") or []
        summary: dict = {
            "pending": len(docs),
            "docs": 0,
            "chunks": 0,
            "failed": [],
            "embedding": self.embedding.describe(),
        }
        for doc in docs:
            doc_id = doc.get("id")
            title = doc.get("title") or ""
            content = doc.get("content") or ""
            try:
                pieces = split_text(content, max_chars=CHUNK_MAX_CHARS, overlap=CHUNK_OVERLAP)
                if not pieces:
                    await self._post(f"/api/v1/system/kb/internal/documents/{doc_id}/fail",
                                     {"reason": "切分结果为空，检查文档内容是否为空"})
                    summary["failed"].append({"docId": doc_id, "title": title, "reason": "切分为空"})
                    continue
                vectors = await self.embedding.embed([p.text for p in pieces])
                payload = {
                    "chunks": [
                        {
                            "index": p.index,
                            "heading": p.heading,
                            "text": p.text,
                            "vector": vec,
                        }
                        for p, vec in zip(pieces, vectors)
                    ]
                }
                await self._post(f"/api/v1/system/kb/internal/documents/{doc_id}/chunks", payload)
                summary["docs"] += 1
                summary["chunks"] += len(pieces)
                logger.info("kb doc synced id=%s title=%s chunks=%s", doc_id, title, len(pieces))
            except EmbeddingUnavailable as e:
                # 向量化不可用是环境问题（余额/网络），标记失败并中断：后面的文档也必然失败
                await self._post(f"/api/v1/system/kb/internal/documents/{doc_id}/fail",
                                 {"reason": str(e)})
                summary["failed"].append({"docId": doc_id, "title": title, "reason": str(e)})
                logger.warning("kb sync aborted on embedding unavailable: %s", e)
                break
            except Exception as e:  # noqa: BLE001
                await self._post(f"/api/v1/system/kb/internal/documents/{doc_id}/fail",
                                 {"reason": f"{type(e).__name__}: {e}"})
                summary["failed"].append({"docId": doc_id, "title": title, "reason": str(e)})
                logger.exception("kb doc sync failed id=%s", doc_id)
        if force_reload:
            await self.reload()
        return summary

    # ---------- 索引 ----------

    async def reload(self) -> int:
        rows = await self._get("/api/v1/system/kb/internal/chunks") or []
        self._index = VectorIndex.from_rows(rows)
        self._loaded_at = time.time()
        logger.info("kb index loaded chunks=%s dims=%s", len(self._index), self._index.dims)
        return len(self._index)

    async def ensure_index(self) -> VectorIndex:
        stale = time.time() - self._loaded_at > settings.kb_index_ttl
        if self._index is not None and not stale:
            return self._index
        async with self._lock:
            # 双重检查：并发请求只重建一次
            stale = time.time() - self._loaded_at > settings.kb_index_ttl
            if self._index is not None and not stale:
                return self._index
            await self.reload()
        assert self._index is not None
        return self._index

    async def search(self, query: str, top_k: int | None = None,
                     min_score: float | None = None) -> list[Hit]:
        index = await self.ensure_index()
        if len(index) == 0:
            return []
        vectors = await self.embedding.embed([query])
        return index.search(
            tuple(vectors[0]),
            top_k=top_k or settings.kb_top_k,
            min_score=settings.kb_min_score if min_score is None else min_score,
        )


kb = KnowledgeBase()
