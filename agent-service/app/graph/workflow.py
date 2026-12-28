"""LangGraph 编排图：把"意图 → 工具 → 观察 → 收敛"显式建模成图。

图结构：

    START → plan ──有工具调用且未超轮次──→ execute ──→ plan
              │                                  │
              ├──无工具调用（已出正文）──→ END      │
              └──超过轮次上限──────────→ exhausted ──→ END

节点职责：
- plan      一轮 LLM 规划：要么产出正文（结束），要么产出 tool_calls（去执行）
- execute   执行工具：指纹去重 → 带用户 token 调后端 → render 解耦 → 结果截断回灌
- exhausted 轮次耗尽兜底，给出可操作提示

设计约束（与旧版手写循环保持一致，前端无需改动）：
1. 事件协议不变：thought / delta / tool / render / done
2. 数值只能来自工具返回；工具异常回灌为 tool 消息，不中断会话
3. 图本身不持有状态，历史与落库都在后端，Agent 重启不丢上下文
"""

import asyncio
import json
import logging
import re
import time
from typing import Any, AsyncIterator, TypedDict

from langgraph.graph import END, StateGraph

from ..llm import LLMUnavailable, chat_stream, current_model
from ..tools.registry import registry
from .prompts import MAX_ROUNDS, MAX_TOOL_CHARS, build_system_prompt

logger = logging.getLogger(__name__)

NO_TOOL_TEXT = "没有查询到可用数据，建议换一种问法或指定具体部门/岗位。"
DEGRADED_TEXT = (
    "模型服务当前不可用（网络或额度原因），已降级为规则模式。\n"
    "你仍可在页面查看：员工档案、梯队规划、流失预警、学习路径与晋升决策。"
)
EXHAUSTED_TEXT = "已达到最大工具调用轮次，请把问题缩小到单个岗位或单个员工后重试。"
DUP_NOTICE = "该查询已执行过，结果为空或已在上文给出，不要重复调用同一工具同一参数。"
CONVERGE_HINT = "不要再调用工具了。请直接基于已获得的信息给出结论；信息不足就明确说未查到。"
# 图级数值校验：回答里的数字必须来自本轮工具结果，否则强制再规划一次
GUARD_HINT = (
    "你上一轮回答里的数字“{n}”没有出现在本轮工具返回结果中。请重新作答并遵守：\n"
    "1) 所有数字必须原样引用工具返回的 total / summary / aggregates 字段，不得自行推算或改写；\n"
    "2) 用户问“在职”时不要传 include_inactive=true（那是含离职/试用口径）；\n"
    "3) 不要重复调用相同参数的工具，已有结果直接引用。"
)
NUM_RE = re.compile(r"\d+(?:\.\d+)?")

# 「没取数就断言查不到」守卫：本轮一次工具都没调，却回答“不存在/未找到”，必须回炉补一次查询
NO_EVIDENCE_RE = re.compile(r"没有找到|未找到|不存在|未查到|查不到|无记录|没有相关|暂无|没有该")
# 越界、闲聊、写操作的正常拒答里也会出现“未查到/没有相关”，那不是缺证据，不能也逼它去调工具
OFFTOPIC_RE = re.compile(
    r"只能回答|仅能回答|无法(提供|回答|获取|查询)|不能(提供|回答|执行|删除)"
    r"|超出.{0,8}(范围|能力)|请(先)?到.{0,10}(页面|后台)|不支持"
)
NO_EVIDENCE_HINT = (
    "你上一轮没有调用任何工具，就直接断言“查不到/不存在”。这属于凭记忆作答，禁止这样做。\n"
    "平台内的员工、岗位、指标、制度都必须先调用工具核实：查人用 search_employees（传 keyword=姓名）"
    "或 get_employee_profile；查制度用 kb_search。请先调用合适的工具，再依据返回结果回答。"
)


def _tool_number_pool(texts: list[str]) -> set[str]:
    """工具结果里出现过的数字，外加由它们两两求得的占比（%）。

    刻意不做加减法派生：两两相减会把任何数字都"算得出来"（例如 142-15=127），
    校验就失去意义。占比是唯一常见的派生表达，保留它避免误报。
    """
    base = {n for t in texts for n in NUM_RE.findall(t)}
    nums = []
    for n in base:
        try:
            nums.append(float(n))
        except ValueError:
            continue
    pool = set(base)
    for a in nums:
        for b in nums:
            if b:
                pool.add(f"{a / b * 100:.1f}")
    return pool


def _find_unbacked_number(answer: str, pool: set[str]) -> str:
    """找出答案里 >=10 且不在工具结果（含派生值）中的数字；没有则返回空串。"""
    for token in NUM_RE.findall(answer):
        try:
            value = float(token)
        except ValueError:
            continue
        if value < 10:
            continue
        if token in pool or f"{value:g}" in pool:
            continue
        return token
    return ""


async def _emit_text(queue: asyncio.Queue, text: str, size: int = 12) -> None:
    """把缓冲好的正文切片推给前端，保持逐字输出的观感。"""
    for i in range(0, len(text), size):
        await queue.put({"event": "delta", "data": {"text": text[i:i + size], "append": True}})


class AgentState(TypedDict, total=False):
    """图状态：消息、本轮工具调用、轮次、累计正文、去重指纹、事件队列。"""

    messages: list[dict[str, Any]]
    tool_calls: list[dict[str, Any]]
    round: int
    text: str
    called: set[str]
    tool_used: list[str]
    allowed: set[str] | None
    ctx: dict[str, Any]
    events: Any  # asyncio.Queue，节点把 SSE 事件推进去，外层边跑边吐
    tool_numbers: list[str]  # 工具返回结果原文，用于图级数值校验
    guard_retry: int  # 数值校验触发次数（最多 1 次）
    no_tool_retry: int  # 「未取数就断言查不到」的纠偏次数（最多 1 次）
    need_replan: bool  # 校验未通过时回到 plan 重答


async def plan_node(state: AgentState) -> dict[str, Any]:
    """一轮规划：流式出正文，或攒齐 tool_calls 交给 execute。

    最终答复先缓冲、做数值校验（必须能在本轮工具结果里找到），
    通过后才切片吐给前端；不通过则加一条纠偏指令回到 plan 重答一次。
    """
    queue: asyncio.Queue = state["events"]
    tools = registry.schemas(state.get("allowed"))
    round_text = ""
    tool_calls: list[dict[str, Any]] = []

    async for kind, value in chat_stream(list(state["messages"]), tools=tools):
        if kind == "delta":
            round_text += value
        else:
            tool_calls = value

    messages = list(state["messages"])
    if tool_calls:
        # 工具轮次需要把 assistant 的 tool_calls 写回消息，否则下一轮模型看不到自己调了什么
        messages.append(
            {
                "role": "assistant",
                "content": None,
                "tool_calls": [
                    {"id": c.get("id"), "type": "function", "function": c["function"]}
                    for c in tool_calls
                ],
            }
        )
        if round_text:
            await _emit_text(queue, round_text)
        return {
            "messages": messages,
            "tool_calls": tool_calls,
            "round": state.get("round", 0) + 1,
            "text": state.get("text", "") + round_text,
            "need_replan": False,
        }

    # 最终答复：先校验数字是否都能在工具结果里找到
    pool = _tool_number_pool(state.get("tool_numbers") or [])
    bad = _find_unbacked_number(round_text, pool) if pool else ""
    retry = state.get("guard_retry") or 0
    if bad and retry < 1:
        logger.warning("numeric guard triggered: %s not in tool results", bad)
        messages.append({"role": "assistant", "content": round_text})
        messages.append({"role": "user", "content": GUARD_HINT.format(n=bad)})
        return {
            "messages": messages,
            "tool_calls": [],
            "round": state.get("round", 0) + 1,
            "guard_retry": retry + 1,
            "need_replan": True,
        }

    # 第二次校验：一次工具都没调却断言“查不到”，强制先取数再答
    no_tool_retry = state.get("no_tool_retry") or 0
    if (not state.get("called") and no_tool_retry < 1
            and state.get("allowed") and NO_EVIDENCE_RE.search(round_text)
            and not OFFTOPIC_RE.search(round_text)):
        logger.warning("no-evidence guard triggered: answered without any tool call")
        messages.append({"role": "assistant", "content": round_text})
        messages.append({"role": "user", "content": NO_EVIDENCE_HINT})
        return {
            "messages": messages,
            "tool_calls": [],
            "round": state.get("round", 0) + 1,
            "no_tool_retry": no_tool_retry + 1,
            "need_replan": True,
        }

    await _emit_text(queue, round_text)
    return {
        "messages": messages,
        "tool_calls": [],
        "round": state.get("round", 0) + 1,
        "text": state.get("text", "") + round_text,
        "need_replan": False,
    }


async def execute_node(state: AgentState) -> dict[str, Any]:
    """执行本轮工具调用：去重 → 调用 → 展示解耦 → 截断回灌。"""
    queue: asyncio.Queue = state["events"]
    ctx = state["ctx"]
    messages = list(state["messages"])
    called = set(state.get("called") or set())
    tool_used = list(state.get("tool_used") or [])
    num_texts = list(state.get("tool_numbers") or [])
    effective = 0

    for call in state.get("tool_calls") or []:
        function = call.get("function") or {}
        name = function.get("name", "")
        try:
            args = json.loads(function.get("arguments") or "{}")
        except json.JSONDecodeError:
            args = {}

        fingerprint = name + json.dumps(args, sort_keys=True, ensure_ascii=False)
        if fingerprint in called:
            # 模型在原地打转：不重复请求后端，直接告知并逼它收敛
            messages.append(
                {
                    "role": "tool",
                    "tool_call_id": call.get("id"),
                    "content": json.dumps({"notice": DUP_NOTICE}, ensure_ascii=False),
                }
            )
            continue
        called.add(fingerprint)
        effective += 1
        tool_used.append(name)
        await queue.put({"event": "tool", "data": {"name": name, "args": args, "status": "running"}})

        try:
            result = await registry.call(name, args, ctx)
            view = result.get("view") if isinstance(result, dict) else None
            if view:
                # 展示解耦：明细交给前端按描述符自己拉，模型只拿摘要
                await queue.put({"event": "render", "data": {"view": view}})
                result = {
                    "total": result.get("total"),
                    "groupBy": result.get("groupBy"),
                    "aggregates": result.get("aggregates"),
                    "records": (result.get("records") or [])[:3],
                    "recordsHint": "仅保留前 3 条样例用于点名，完整名单由界面卡片加载",
                }
            content = json.dumps(result, ensure_ascii=False, default=str)
            if len(content) > MAX_TOOL_CHARS:
                content = content[:MAX_TOOL_CHARS] + "...(已截断)"
            status = "ok"
        except Exception as e:  # noqa: BLE001
            logger.warning("tool %s failed: %s", name, e)
            content = json.dumps({"error": str(e)}, ensure_ascii=False)
            status = "error"

        messages.append({"role": "tool", "tool_call_id": call.get("id"), "content": content})
        num_texts.append(content)
        await queue.put({"event": "tool", "data": {"name": name, "status": status}})

    if effective == 0:
        # 本轮全是重复调用：追加一条强制收敛指令，避免轮次空转
        messages.append({"role": "user", "content": CONVERGE_HINT})

    return {"messages": messages, "called": called, "tool_used": tool_used,
            "tool_calls": [], "tool_numbers": num_texts}


async def exhausted_node(state: AgentState) -> dict[str, Any]:
    """轮次耗尽：不再调模型，直接给可操作提示。"""
    return {"text": EXHAUSTED_TEXT, "tool_calls": []}


def route_after_plan(state: AgentState) -> str:
    """条件边：数值校验未通过 → 回 plan 重答；有工具调用且未超轮次 → execute；否则收敛结束。

    `round` 记的是 plan 节点执行次数。允许 MAX_ROUNDS 次工具执行，
    执行完后还会再进一次 plan，让模型基于最后一批工具结果作答；
    若它仍坚持调工具，此时 round 已超过上限，走 exhausted。
    """
    if state.get("need_replan"):
        return "plan"
    if not state.get("tool_calls"):
        return "done"
    if state.get("round", 0) > MAX_ROUNDS:
        return "exhausted"
    return "execute"


def build_graph():
    """编译编排图（无 checkpointer：上下文由后端会话表承载，Agent 保持无状态）。"""
    graph = StateGraph(AgentState)
    graph.add_node("plan", plan_node)
    graph.add_node("execute", execute_node)
    graph.add_node("exhausted", exhausted_node)
    graph.set_entry_point("plan")
    graph.add_conditional_edges(
        "plan",
        route_after_plan,
        {"execute": "execute", "done": END, "exhausted": "exhausted", "plan": "plan"},
    )
    graph.add_edge("execute", "plan")
    graph.add_edge("exhausted", END)
    return graph.compile()


GRAPH = build_graph()


async def stream_reply(
    message: str,
    session_id: str,
    ctx: dict[str, Any],
    history: list[dict[str, Any]],
    allowed: set[str] | None = None,
) -> AsyncIterator[dict[str, Any]]:
    """跑一次图，并把节点推来的事件按 SSE 顺序吐出去。

    用"节点写队列 + 外层读队列"的方式流式输出：图在后台任务里跑，
    节点每产生一个 delta/tool/render 就立刻可见，不必等整轮结束。
    """
    started = time.perf_counter()
    page = ctx.get("page") or ""
    yield {"event": "thought", "data": {"agent": "supervisor", "step": "解析意图并选择工具", "page": page}}

    if not registry.schemas(allowed):
        yield {"event": "delta", "data": {"text": "当前账号没有可用的查询工具，请使用有权限的账号登录，或到对应页面查看。"}}
        yield {
            "event": "done",
            "data": {
                "sessionId": session_id,
                "degraded": False,
                "model": current_model(),
                "tools": [],
                "elapsed": round(time.perf_counter() - started, 2),
            },
        }
        return

    queue: asyncio.Queue = asyncio.Queue()
    state: AgentState = {
        "messages": [
            {"role": "system", "content": build_system_prompt(page, ctx)},
            *history[-8:],
            {"role": "user", "content": message},
        ],
        "tool_calls": [],
        "round": 0,
        "text": "",
        "called": set(),
        "tool_used": [],
        "tool_numbers": [],
        "guard_retry": 0,
        "no_tool_retry": 0,
        "need_replan": False,
        "allowed": allowed,
        "ctx": ctx,
        "events": queue,
    }

    async def run() -> dict[str, Any]:
        try:
            return await GRAPH.ainvoke(state)
        finally:
            await queue.put(None)  # 结束哨兵：无论成功失败都要让外层退出

    task = asyncio.create_task(run())
    degraded = False
    streamed = False
    result: dict[str, Any] = {}

    try:
        while True:
            event = await queue.get()
            if event is None:
                break
            if event["event"] == "delta":
                streamed = True
            yield event
        result = await task
    except LLMUnavailable as e:
        logger.warning("llm unavailable, fallback: %s", e)
        degraded = True
        result = {"text": DEGRADED_TEXT, "tool_used": []}

    text = (result.get("text") or "").strip() or NO_TOOL_TEXT
    tool_used = result.get("tool_used") or []

    if not streamed:
        # 未产生增量（降级/兜底分支），补一次整体下发
        yield {"event": "delta", "data": {"text": text}}

    yield {
        "event": "done",
        "data": {
            "sessionId": session_id,
            "degraded": degraded,
            "model": current_model(),
            "tools": tool_used,
            "elapsed": round(time.perf_counter() - started, 2),
        },
    }
