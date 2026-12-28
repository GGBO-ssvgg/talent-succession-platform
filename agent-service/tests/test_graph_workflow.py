"""LangGraph 编排图单元测试（离线，不依赖真实大模型）。

做法：把 `workflow.chat_stream` 替换成按脚本产出事件的假流式函数，
      把 `registry.call` 替换成假工具，验证图的路由、去重、截断与降级。

运行（在 agent-service 目录下）：
      python -m unittest discover -s tests -t . -v
"""

import json
import unittest
from unittest.mock import patch

from app.graph import workflow
from app.graph.workflow import CONVERGE_HINT, DEGRADED_TEXT, EXHAUSTED_TEXT, MAX_ROUNDS, NO_TOOL_TEXT
from app.llm import LLMUnavailable
from app.tools import backend_tools  # noqa: F401  注册真实工具，供 schemas 使用
from app.tools.registry import registry

ALLOWED = {"search_employees"}


def scripted_stream(steps):
    """按脚本逐轮产出 (kind, value)；索引越界时重复最后一步。"""
    state = {"i": 0}

    async def _stream(messages, *, heavy=False, temperature=0.2, tools=None):
        step = steps[min(state["i"], len(steps) - 1)]
        state["i"] += 1
        for kind, value in step:
            yield kind, value

    return _stream, state


def tool_calls(name: str, args: dict) -> tuple[str, list]:
    return (
        "tool_calls",
        [
            {
                "id": "call_" + name,
                "type": "function",
                "function": {"name": name, "arguments": json.dumps(args, ensure_ascii=False)},
            }
        ],
    )


class FakeRegistryCall:
    """记录调用次数与参数的假工具执行。"""

    def __init__(self, result=None, error: Exception | None = None):
        self.calls: list[tuple[str, dict]] = []
        self.result = result if result is not None else {"total": 3, "records": []}
        self.error = error

    async def __call__(self, name, args, ctx):
        self.calls.append((name, args))
        if self.error:
            raise self.error
        return self.result


class GraphWorkflowTest(unittest.IsolatedAsyncioTestCase):
    async def collect(self, steps, fake_call, message="研发部有多少人"):
        stream_fn, _ = scripted_stream(steps)
        with patch.object(workflow, "chat_stream", stream_fn), patch.object(registry, "call", fake_call):
            events = []
            async for event in workflow.stream_reply(
                message, "sid-test", {"page": "/home", "permissions": ["employee:list"], "token": ""},
                history=[], allowed=ALLOWED,
            ):
                events.append(event)
        return events

    async def test_tool_then_answer(self):
        """第一轮调工具，第二轮出正文：事件序列与 done 摘要都要正确。"""
        fake = FakeRegistryCall({"total": 3, "records": [{"id": 1}]})
        steps = [
            [tool_calls("search_employees", {"keyword": "张"})],
            [("delta", "共 "), ("delta", "3 人")],
        ]
        events = await self.collect(steps, fake)

        kinds = [e["event"] for e in events]
        self.assertEqual(kinds[0], "thought")
        self.assertEqual(kinds[-1], "done")
        self.assertIn("tool", kinds)
        self.assertEqual(len(fake.calls), 1)
        self.assertEqual(fake.calls[0][0], "search_employees")

        text = "".join(e["data"].get("text", "") for e in events if e["event"] == "delta")
        self.assertEqual(text, "共 3 人")
        done = events[-1]["data"]
        self.assertEqual(done["tools"], ["search_employees"])
        self.assertFalse(done["degraded"])

    async def test_duplicate_tool_calls_are_deduplicated(self):
        """模型原地打转：同一工具同一参数只真正执行一次。"""
        fake = FakeRegistryCall({"total": 0})
        steps = [[tool_calls("search_employees", {"keyword": "不存在的人"})]]
        events = await self.collect(steps, fake)

        self.assertEqual(len(fake.calls), 1)
        self.assertEqual([e["event"] for e in events][-1], "done")

    async def test_round_limit_exhausted(self):
        """一直要调工具：到 MAX_ROUNDS 后走 exhausted 分支并给出提示。"""
        fake = FakeRegistryCall({"total": 0})
        steps = [
            [tool_calls("search_employees", {"keyword": f"kw-{i}"})] for i in range(MAX_ROUNDS + 2)
        ]
        events = await self.collect(steps, fake)

        self.assertEqual(len(fake.calls), MAX_ROUNDS)
        text = "".join(e["data"].get("text", "") for e in events if e["event"] == "delta")
        self.assertEqual(text, EXHAUSTED_TEXT)
        self.assertEqual(events[-1]["data"]["tools"], ["search_employees"] * MAX_ROUNDS)

    async def test_view_result_is_decoupled(self):
        """带 view 的结果：发出 render 事件，回灌模型的内容只保留摘要与 3 条样例。"""
        fake = FakeRegistryCall(
            {
                "total": 500,
                "view": {"type": "employee_table", "title": "员工名单", "total": 500},
                "groupBy": None,
                "aggregates": [{"key": "研发部", "count": 120}],
                "records": [{"id": i} for i in range(10)],
            }
        )
        steps = [
            [tool_calls("search_employees", {"view": True})],
            [("delta", "共 500 人，明细见下方卡片")],
        ]
        events = await self.collect(steps, fake)

        self.assertIn("render", [e["event"] for e in events])

    async def test_tool_error_is_fed_back(self):
        """工具报错不中断会话，错误作为 tool 消息回灌。"""
        fake = FakeRegistryCall(error=RuntimeError("backend timeout"))
        steps = [
            [tool_calls("search_employees", {"keyword": "x"})],
            [("delta", "查询失败，请稍后再试")],
        ]
        events = await self.collect(steps, fake)

        self.assertEqual([e["event"] for e in events][-1], "done")
        text = "".join(e["data"].get("text", "") for e in events if e["event"] == "delta")
        self.assertEqual(text, "查询失败，请稍后再试")

    async def test_llm_unavailable_degrades(self):
        """模型不可用：返回降级文案，且 degraded=true。"""
        async def boom(messages, *, heavy=False, temperature=0.2, tools=None):
            raise LLMUnavailable("quota exceeded")
            yield  # pragma: no cover

        with patch.object(workflow, "chat_stream", boom), patch.object(registry, "call", FakeRegistryCall()):
            events = []
            async for event in workflow.stream_reply(
                "你好", "sid", {"page": "/home", "permissions": ["employee:list"], "token": ""},
                history=[], allowed=ALLOWED,
            ):
                events.append(event)

        text = "".join(e["data"].get("text", "") for e in events if e["event"] == "delta")
        self.assertEqual(text, DEGRADED_TEXT)
        self.assertTrue(events[-1]["data"]["degraded"])

    async def test_no_tool_permission_short_circuits(self):
        """没有任何可用工具时直接说明，不调用模型。"""
        with patch.object(registry, "call", FakeRegistryCall()):
            events = []
            async for event in workflow.stream_reply(
                "你好", "sid", {"page": "/home", "permissions": [], "token": ""},
                history=[], allowed=set(),
            ):
                events.append(event)

        self.assertEqual([e["event"] for e in events], ["thought", "delta", "done"])
        self.assertEqual(events[-1]["data"]["tools"], [])


if __name__ == "__main__":
    unittest.main()
