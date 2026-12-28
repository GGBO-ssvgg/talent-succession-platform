"""工具注册中心。

一个工具 = 名称 + 自然语言描述 + JSON Schema 参数 + 所需权限 + 调用实现。
Agent 只通过本注册表拿到工具，不直接 import 业务代码，保证权限与审计可统一拦截。
"""

import inspect
import json
import logging
import time
from dataclasses import dataclass, field
from typing import Any, Awaitable, Callable

import httpx

from ..config import settings

logger = logging.getLogger(__name__)

Handler = Callable[..., Awaitable[Any]]


@dataclass
class Tool:
    name: str
    description: str
    parameters: dict[str, Any]
    handler: Handler
    permission: str | tuple[str, ...] = "employee:read"
    timeout: float = 10.0
    owner: str = ""  # 归属模块，便于排查

    def schema(self) -> dict[str, Any]:
        return {
            "type": "function",
            "function": {
                "name": self.name,
                "description": self.description,
                "parameters": self.parameters,
            },
        }


@dataclass
class ToolRegistry:
    _tools: dict[str, Tool] = field(default_factory=dict)

    def register(
        self,
        *,
        name: str,
        description: str,
        parameters: dict[str, Any],
        permission: str | tuple[str, ...] = "employee:read",
        timeout: float = 10.0,
        owner: str = "",
    ) -> Callable[[Handler], Handler]:
        def wrapper(fn: Handler) -> Handler:
            if name in self._tools:
                raise ValueError(f"tool duplicated: {name}")
            self._tools[name] = Tool(
                name=name,
                description=description,
                parameters=parameters,
                handler=fn,
                permission=permission,
                timeout=timeout,
                owner=owner,
            )
            return fn

        return wrapper

    def get(self, name: str) -> Tool:
        if name not in self._tools:
            raise KeyError(f"unknown tool: {name}")
        return self._tools[name]

    def schemas(self, allowed: set[str] | None = None) -> list[dict[str, Any]]:
        return [
            t.schema()
            for t in self._tools.values()
            if allowed is None or t.name in allowed
        ]

    def names(self) -> list[str]:
        return sorted(self._tools)

    def all(self) -> list[Tool]:
        return list(self._tools.values())

    async def call(self, name: str, args: dict[str, Any], ctx: dict[str, Any]) -> Any:
        """统一调用入口：权限校验 -> 执行 -> 审计落库（ai_tool_call_log）。

        审计失败不阻断业务，只记日志；未登录（无 token）的调用不落库，
        避免把匿名调用记到任意用户名下。
        """
        tool = self._tools.get(name)
        started = time.perf_counter()
        if tool is None:
            await self._report(name, args, ctx, False, f"unknown tool: {name}", started)
            raise KeyError(f"unknown tool: {name}")
        if tool.permission and not _has_permission(ctx, tool.permission):
            # 无权限调用本身就是要留痕的事件，记失败后再抛
            await self._report(name, args, ctx, False,
                               f"permission denied: {tool.permission}", started)
            raise PermissionError(f"permission denied: {tool.permission}")
        logger.info("tool call name=%s args=%s", name, args)
        try:
            result = tool.handler(**args, ctx=ctx)
            if inspect.isawaitable(result):
                result = await result
        except Exception as e:  # noqa: BLE001
            await self._report(name, args, ctx, False, str(e), started)
            raise
        await self._report(name, args, ctx, True, None, started, result)
        return result

    async def _report(self, name: str, args: dict[str, Any], ctx: dict[str, Any],
                      success: bool, error: str | None, started: float,
                      result: Any = None) -> None:
        """把一次调用上报给后端落库；任何异常都吞掉，审计不能影响对话。"""
        token = ctx.get("token")
        if not token:
            return
        summary = ""
        if result is not None:
            try:
                summary = json.dumps(result, ensure_ascii=False, default=str)
            except (TypeError, ValueError):
                summary = str(result)
        payload = {
            "sessionId": ctx.get("session_id"),
            "agentKey": ctx.get("agent_key") or "supervisor",
            "toolName": name,
            "args": json.dumps(args, ensure_ascii=False, default=str),
            "resultSummary": summary[:1000],
            "success": success,
            "errorMsg": (error or "")[:500] or None,
            "costMs": int((time.perf_counter() - started) * 1000),
        }
        url = settings.backend_base_url.rstrip("/") + "/api/v1/agent/tools/call-log"
        try:
            async with httpx.AsyncClient(timeout=3.0) as client:
                await client.post(url, json=payload, headers={"satoken": token})
        except Exception as e:  # noqa: BLE001
            logger.warning("tool call audit failed: %s", e)


def has_permission(permission: str | tuple[str, ...], permissions: list[str]) -> bool:
    """权限码可为单个或元组，元组内任一命中即放行（与后端 SaMode.OR 对齐）。"""
    if not permission:
        return True
    codes = (permission,) if isinstance(permission, str) else permission
    return "*" in permissions or any(code in permissions for code in codes)


def _has_permission(ctx: dict[str, Any], permission: str | tuple[str, ...]) -> bool:
    perms = ctx.get("permissions") or []
    return has_permission(permission, perms)


registry = ToolRegistry()
