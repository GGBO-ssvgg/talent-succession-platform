"""向量化客户端：OpenAI 兼容的 /embeddings 接口。

设计要点：
- 与对话模型解耦（独立 base_url / key / model），换聊天模型不会让已建索引失效；
- 失败一律抛 EmbeddingUnavailable，携带上游原始错误，便于区分"余额不足"和"网络不通"；
- 不缓存、不重试：知识库入库是离线批量操作，失败直接暴露给人处理更合适。
"""

from __future__ import annotations

import logging

import httpx

from ..config import settings

logger = logging.getLogger(__name__)

# 单次请求最多送多少条文本：智谱限制 64 条，这里保守取 10，避免长文本触发请求体过大
BATCH_SIZE = 10


class EmbeddingUnavailable(RuntimeError):
    """向量化不可用：未配置凭据、余额不足、网络失败等。"""


class EmbeddingClient:
    def __init__(
        self,
        base_url: str | None = None,
        api_key: str | None = None,
        model: str | None = None,
        timeout: float | None = None,
    ) -> None:
        cfg_base, cfg_key, cfg_model = settings.embedding_resolved()
        self.base_url = (base_url or cfg_base).rstrip("/")
        self.api_key = api_key or cfg_key
        self.model = model or cfg_model
        self.timeout = timeout or settings.embedding_timeout

    @property
    def configured(self) -> bool:
        return bool(self.api_key) and not self.api_key.startswith("sk-your")

    def describe(self) -> str:
        return f"{self.model} @ {self.base_url}"

    async def embed(self, texts: list[str]) -> list[list[float]]:
        """批量向量化。返回顺序与输入一致。"""
        if not texts:
            return []
        if not self.configured:
            raise EmbeddingUnavailable("未配置 embedding 凭据（EMBEDDING_API_KEY / LLM_API_KEY）")

        out: list[list[float]] = []
        async with httpx.AsyncClient(timeout=self.timeout, trust_env=False) as client:
            for start in range(0, len(texts), BATCH_SIZE):
                batch = texts[start:start + BATCH_SIZE]
                payload = {"model": self.model, "input": batch}
                try:
                    resp = await client.post(
                        f"{self.base_url}/embeddings",
                        headers={"Authorization": f"Bearer {self.api_key}"},
                        json=payload,
                    )
                except Exception as e:  # noqa: BLE001
                    raise EmbeddingUnavailable(f"向量化请求失败：{type(e).__name__}: {e}") from e
                if resp.status_code != 200:
                    raise EmbeddingUnavailable(
                        f"向量化接口返回 {resp.status_code}：{resp.text[:200]}"
                    )
                body = resp.json()
                data = body.get("data") or []
                if len(data) != len(batch):
                    raise EmbeddingUnavailable(
                        f"向量化返回条数不符：期望 {len(batch)}，实际 {len(data)}"
                    )
                # 按 index 排序，防止上游乱序返回
                for item in sorted(data, key=lambda d: d.get("index", 0)):
                    out.append(list(item.get("embedding") or []))
        return out
