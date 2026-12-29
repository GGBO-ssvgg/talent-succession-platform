import logging

import httpx
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """全局配置。所有密钥只从环境变量 / .env 读取，禁止硬编码。"""

    llm_base_url: str = "https://api.deepseek.com/v1"
    llm_api_key: str = ""
    llm_model: str = "deepseek-flash"
    llm_model_heavy: str = "deepseek-v4-pro"
    llm_timeout: float = 30.0
    llm_max_retry: int = 1

    backend_base_url: str = "http://localhost:8080"
    internal_token: str = "dev-internal-token"

    # 向量化配置独立于对话模型：换聊天模型不应影响已建好的知识库索引。
    # 留空则回退到 llm_*（同一平台通常同一套凭据）。
    embedding_base_url: str = ""
    embedding_api_key: str = ""
    embedding_model: str = "embedding-3"
    embedding_timeout: float = 30.0

    # 知识库检索参数
    # 注意 min_score 只是"近零噪声"地板：实测 embedding-3 下无关问题与制度片段也有 0.55~0.59，
    # 正例 0.69~0.78，两者无法用绝对阈值分开。真正的相关性判断交给提示词规则 18（片段无关就答未查到）。
    kb_top_k: int = 5
    kb_min_score: float = 0.25
    kb_index_ttl: float = 60.0

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        case_sensitive=False,
        extra="ignore",
    )

    def model_for(self, heavy: bool = False) -> str:
        return self.llm_model_heavy if heavy else self.llm_model

    def embedding_resolved(self) -> tuple[str, str, str]:
        """返回向量化用的 (base_url, api_key, model)。未单独配置时复用对话模型凭据。"""
        base = (self.embedding_base_url or self.llm_base_url).rstrip("/")
        key = self.embedding_api_key or self.llm_api_key
        return base, key, self.embedding_model


settings = Settings()

# 内部接口复用的 HTTP 客户端：trust_env=False 跳过系统代理探测，
# 否则本地请求会被代理设置拖慢（实测每次 ~0.6s）甚至劫持。
HTTP = httpx.AsyncClient(timeout=httpx.Timeout(10.0, connect=5.0), trust_env=False)


async def sync_llm_config() -> dict | None:
    """拉取后端当前生效的大模型方案并应用到 llm 模块。

    每次对话都拉一次，保证前端「模型配置」弹窗改完立即生效，不用重启 Agent。
    后端不可达或没有启用方案时回退到 .env，保证 Agent 仍能工作。
    """
    from . import llm
    import httpx

    url = settings.backend_base_url.rstrip("/") + "/api/v1/system/llm/runtime"
    try:
        # 复用连接池：每次对话都会调一次，新建客户端要重做连接与代理探测（~0.6s）
        resp = await HTTP.get(url, headers={"X-Internal-Token": settings.internal_token}, timeout=5.0)
        body = resp.json()
        if body.get("code") != 0:
            raise RuntimeError(body.get("msg") or "backend error")
        data = body.get("data")
        if not data:
            llm.apply_runtime(None, None, None, None)
            return None
        llm.apply_runtime(
            data.get("baseUrl"),
            data.get("apiKey"),
            data.get("modelName"),
            data.get("modelHeavy") or None,
        )
        return data
    except Exception as e:  # noqa: BLE001
        logging.getLogger(__name__).warning("sync llm config failed, fallback to .env: %s", e)
        llm.apply_runtime(None, None, None, None)
        return None
