"""Agent 服务入口。

对外接口：
  GET  /health         探活
  GET  /agent/tools    工具与 Agent 清单
  POST /agent/chat     SSE 流式对话（需透传用户 satoken）

事件类型：thought / tool / delta / done / error
"""

import asyncio
import json
import logging
from typing import Any

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from .agents.registry import AGENTS
from .config import HTTP, settings, sync_llm_config
from .graph.supervisor import stream_reply
from .tools import backend_tools, kb_tools  # noqa: F401  注册工具
from .tools.registry import has_permission, registry

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")

app = FastAPI(title="Talent Platform Agent Service", version="0.2.0")

app.add_middleware(
    CORSMiddleware,
    allow_origin_regex=r"http://(localhost|127\.0\.0\.1):\d+",
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


class ChatRequest(BaseModel):
    sessionId: str = Field(..., description="会话 ID，前端生成")
    message: str = Field(..., min_length=1, max_length=2000)
    context: dict[str, Any] = Field(default_factory=dict)


def sse(event: str, data: dict[str, Any]) -> str:
    return f"event: {event}\ndata: {json.dumps(data, ensure_ascii=False)}\n\n"


def normalize_page(raw: Any) -> str:
    """页面上下文只保留路由路径：去掉查询串、锚点与尾部斜杠，统一以 / 开头。"""
    if not raw:
        return ""
    path = str(raw).split("?")[0].split("#")[0].strip()
    if not path:
        return ""
    if not path.startswith("/"):
        path = "/" + path
    return path.rstrip("/") or "/"


async def load_identity(token: str) -> tuple[dict[str, Any], list[str]]:
    """向后端换取当前登录用户的身份与权限码。

    工具权限必须用后端真实权限码比对（如 employee:list），否则会全部被拒。
    拿不到身份时返回空权限，工具层会拒绝所有调用，前端看到"无权限"而不是崩溃。
    """
    if not token:
        return {}, []
    url = settings.backend_base_url.rstrip("/") + "/api/v1/auth/me"
    try:
        resp = await HTTP.get(url, headers={"satoken": token}, timeout=10.0)
        body = resp.json()
        if body.get("code") != 0:
            return {}, []
        me = body.get("data") or {}
        return me, list(me.get("permissions") or [])
    except Exception as e:  # noqa: BLE001
        logging.warning("load identity failed: %s", e)
        return {}, []


BASE = settings.backend_base_url.rstrip("/")

# 后台任务集合：落库这类"失败也不该影响回答"的动作丢进去，避免阻塞首字节
_BG: set[asyncio.Task] = set()


def _bg(coro) -> None:
    task = asyncio.create_task(coro)
    _BG.add(task)
    task.add_done_callback(_BG.discard)


async def load_history(token: str, session_id: str, limit: int = 10) -> list[dict[str, Any]]:
    """从后端读该会话的历史消息，已按时间正序。

    读不到就返回空列表——上下文丢失只是效果变差，不该让对话失败。
    """
    if not token:
        return []
    try:
        resp = await HTTP.get(
            f"{BASE}/api/v1/agent/sessions/internal/{session_id}/history",
            params={"limit": limit},
            headers={"satoken": token},
            timeout=8.0,
        )
        body = resp.json()
        if body.get("code") != 0:
            return []
        return list(body.get("data") or [])
    except Exception as e:  # noqa: BLE001
        logging.warning("load history failed: %s", e)
        return []


async def save_message(
    token: str, session_id: str, role: str, content: str, cost_ms: Any = None
) -> None:
    """把一条消息落到后端会话表。会话不存在时后端自动创建并用首条消息作标题。"""
    if not token or not content:
        return
    payload: dict[str, Any] = {"role": role, "content": content}
    if cost_ms is not None:
        try:
            payload["costMs"] = int(round(float(cost_ms) * 1000))
        except (TypeError, ValueError):
            pass
    try:
        await HTTP.post(
            f"{BASE}/api/v1/agent/sessions/internal/{session_id}/messages",
            json=payload,
            headers={"satoken": token},
            timeout=8.0,
        )
    except Exception as e:  # noqa: BLE001
        logging.warning("save message failed: %s", e)


@app.get("/health")
async def health() -> dict[str, Any]:
    await sync_llm_config()
    from .llm import current_model, is_configured

    return {
        "status": "UP",
        "model": current_model(),
        "modelHeavy": current_model(True),
        "llmConfigured": is_configured(),
        "agents": len(AGENTS),
        "tools": len(registry.names()),
    }


@app.get("/agent/tools")
async def list_tools() -> dict[str, Any]:
    # 角色白名单只保留真实注册的工具，配置写错时打日志而不是把错名字返回给前端
    known = set(registry.names())
    agents = []
    for a in AGENTS.values():
        unknown = [t for t in a.tools if t not in known]
        if unknown:
            logging.warning("agent %s 配置了未注册的工具：%s", a.key, unknown)
        agents.append({
            "key": a.key,
            "title": a.title,
            "owner": a.owner,
            "tools": [t for t in a.tools if t in known],
        })
    return {"tools": registry.schemas(), "agents": agents}


@app.post("/agent/kb/sync")
async def kb_sync(request: Request) -> dict[str, Any]:
    """把待向量化文档切分并向量化后回写后端。需要 kb:manage 权限（管理员）。"""
    token = request.headers.get("satoken", "")
    _me, permissions = await load_identity(token)
    if not has_permission("kb:manage", permissions):
        return {"code": 1403, "msg": "需要知识库管理权限", "data": None}
    from .rag.store import kb

    summary = await kb.sync()
    return {"code": 0, "msg": "ok", "data": summary}


@app.get("/agent/kb/status")
async def kb_status() -> dict[str, Any]:
    """查看索引状态：分块数、维度分布、embedding 模型与凭据是否就绪。"""
    from .rag.store import kb

    try:
        index = await kb.ensure_index()
        chunks = len(index)
        dims = index.dims
    except Exception as e:  # noqa: BLE001
        return {"code": 1500, "msg": f"索引加载失败：{e}", "data": None}
    return {
        "code": 0,
        "msg": "ok",
        "data": {
            "chunks": chunks,
            "dims": dims,
            "embeddingModel": kb.embedding.model,
            "embeddingConfigured": kb.embedding.configured,
            "topK": settings.kb_top_k,
            "minScore": settings.kb_min_score,
        },
    }


@app.post("/agent/chat")
async def chat_endpoint(req: ChatRequest, request: Request) -> StreamingResponse:
    token = request.headers.get("satoken", "")
    # 每次对话拉一次生效方案，前端改配置后立即生效，无需重启 Agent
    await sync_llm_config()
    # 身份与历史互不依赖，并发拉取；用户消息改为后台落库，不阻塞首字节
    (me, permissions), history = await asyncio.gather(
        load_identity(token), load_history(token, req.sessionId)
    )
    ctx = {
        "user_id": me.get("id") or req.context.get("userId"),
        "user_name": me.get("realName") or me.get("username"),
        "employee_id": me.get("employeeId"),
        "dept_id": me.get("deptId") if me.get("deptId") is not None else req.context.get("deptId"),
        "permissions": permissions,
        "token": token,
        # 审计用：工具调用日志按会话归集
        "session_id": req.sessionId,
        "agent_key": "supervisor",
        # 前端所在页面，用于调整提示词与建议，不限制工具权限
        "page": normalize_page(req.context.get("page")),
    }
    # 只把当前用户有权使用的工具交给模型，避免模型反复撞权限墙
    allowed = {t.name for t in registry.all() if has_permission(t.permission, permissions)}
    if not allowed:
        logging.warning("no agent tools allowed for user: %s", me.get("username"))

    # 上下文从后端读，落库也在后端做：重启 Agent 服务不会丢历史
    # 用户消息在开始时就落库，避免模型报错时这轮提问完全丢失（后台执行，不拖慢首字节）
    _bg(save_message(token, req.sessionId, "user", req.message))

    async def gen():
        answer = ""
        elapsed = None
        try:
            async for ev in stream_reply(req.message, req.sessionId, ctx, history, allowed=allowed):
                if ev["event"] == "delta":
                    # 流式分片只累积，不落库：一次回答有几百个 delta，
                    # 逐片入库会把一条回答存成几百行
                    answer += str(ev["data"].get("text", ""))
                elif ev["event"] == "done":
                    elapsed = ev["data"].get("elapsed")
                yield sse(ev["event"], ev["data"])
        except Exception as e:  # noqa: BLE001
            logging.exception("agent stream failed")
            yield sse("error", {"message": str(e)})
        finally:
            # 助手回答整体落库一次
            if answer.strip():
                await save_message(token, req.sessionId, "assistant", answer, elapsed)

    return StreamingResponse(
        gen(),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"},
    )
