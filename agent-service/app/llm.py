"""大模型客户端：单入口 + 超时 + 重试 1 次 + 流式 + 失败可降级。

约定：
- 业务代码只调 chat() / chat_stream()，不直接 new OpenAI 客户端
- 模型名与 base_url 一律来自运行期配置（数据库方案优先，.env 兜底），代码里不写死
- 超时/额度/网络失败抛 LLMUnavailable，由调用方决定降级为规则模板
"""

import logging
from typing import Any, AsyncIterator

from openai import AsyncOpenAI, APIConnectionError, APIStatusError, APITimeoutError, RateLimitError

from .config import settings

logger = logging.getLogger(__name__)


class LLMUnavailable(RuntimeError):
    """模型不可用（超时、额度、网络、鉴权）。调用方应降级到规则模板。"""


# 当前生效的连接参数：由 config_store 按对话请求刷新
_runtime: dict[str, Any] = {}


def apply_runtime(base_url: str | None, api_key: str | None, model: str | None,
                  model_heavy: str | None) -> None:
    """切换当前会话使用的模型方案。空值表示沿用 .env 配置。"""
    _runtime["base_url"] = base_url or settings.llm_base_url
    _runtime["api_key"] = api_key or settings.llm_api_key
    _runtime["model"] = model or settings.llm_model
    _runtime["model_heavy"] = model_heavy or settings.llm_model_heavy


def _active(key: str) -> Any:
    return _runtime.get(key) or getattr(settings, key)


def _model_for(heavy: bool) -> str:
    return _runtime.get("model_heavy" if heavy else "model") or (
        settings.llm_model_heavy if heavy else settings.llm_model
    )


_client: AsyncOpenAI | None = None
_client_sig: tuple[str, str] | None = None


def _get_client() -> AsyncOpenAI:
    """按 (base_url, api_key) 缓存客户端；配置切换后自动重建。"""
    global _client, _client_sig
    sig = (str(_active("llm_base_url")), str(_active("llm_api_key")))
    if _client is None or _client_sig != sig:
        _client = AsyncOpenAI(
            api_key=sig[1],
            base_url=sig[0],
            timeout=settings.llm_timeout,
            max_retries=0,
        )
        _client_sig = sig
    return _client


def is_configured() -> bool:
    return bool(_active("llm_api_key"))


def current_model(heavy: bool = False) -> str:
    return _model_for(heavy)


async def chat(
    messages: list[dict[str, Any]],
    *,
    heavy: bool = False,
    temperature: float = 0.2,
    tools: list[dict[str, Any]] | None = None,
) -> dict[str, Any]:
    """非流式调用，返回原始 message 对象（含 content / tool_calls）。"""
    payload: dict[str, Any] = {
        "model": _model_for(heavy),
        "messages": messages,
        "temperature": temperature,
    }
    if tools:
        payload["tools"] = tools
        payload["tool_choice"] = "auto"

    last_error: Exception | None = None
    for attempt in range(settings.llm_max_retry + 1):
        try:
            resp = await _get_client().chat.completions.create(**payload)
            return resp.choices[0].message.model_dump()
        except (APITimeoutError, APIConnectionError, RateLimitError, APIStatusError) as e:
            last_error = e
            logger.warning("llm call failed (attempt=%s): %s", attempt + 1, e)
        except Exception as e:  # noqa: BLE001
            last_error = e
            logger.exception("llm call unexpected error")
    raise LLMUnavailable(str(last_error))


async def chat_stream(
    messages: list[dict[str, Any]],
    *,
    heavy: bool = False,
    temperature: float = 0.2,
    tools: list[dict[str, Any]] | None = None,
) -> AsyncIterator[tuple[str, Any]]:
    """流式调用，逐块产出。

    产出二元组 (kind, value)：
    - ("delta", 文本片段)   正常文字增量，前端直接追加即可实现打字机效果
    - ("tool_calls", 完整 message 的 tool_calls) 工具调用需要完整参数，攒齐后一次性给出

    工具调用轮次里模型通常不吐正文，此时不会有 delta 事件，前端表现为"思考中"。
    """
    payload: dict[str, Any] = {
        "model": _model_for(heavy),
        "messages": messages,
        "temperature": temperature,
        "stream": True,
    }
    if tools:
        payload["tools"] = tools
        payload["tool_choice"] = "auto"

    last_error: Exception | None = None
    for attempt in range(settings.llm_max_retry + 1):
        tool_acc: dict[int, dict[str, Any]] = {}
        try:
            stream = await _get_client().chat.completions.create(**payload)
            async for chunk in stream:
                if not chunk.choices:
                    continue
                delta = chunk.choices[0].delta
                piece = getattr(delta, "content", None)
                if piece:
                    yield "delta", piece
                for call in getattr(delta, "tool_calls", None) or []:
                    slot = tool_acc.setdefault(call.index, {"id": "", "type": "function",
                                                            "function": {"name": "", "arguments": ""}})
                    if getattr(call, "id", None):
                        slot["id"] = call.id
                    fn = getattr(call, "function", None)
                    if fn is not None:
                        if getattr(fn, "name", None):
                            slot["function"]["name"] += fn.name
                        if getattr(fn, "arguments", None):
                            slot["function"]["arguments"] += fn.arguments
            if tool_acc:
                yield "tool_calls", [tool_acc[i] for i in sorted(tool_acc)]
            return
        except (APITimeoutError, APIConnectionError, RateLimitError, APIStatusError) as e:
            last_error = e
            logger.warning("llm stream failed (attempt=%s): %s", attempt + 1, e)
        except Exception as e:  # noqa: BLE001
            last_error = e
            logger.exception("llm stream unexpected error")
    raise LLMUnavailable(str(last_error))