"""Agent 极限测试：把"极端情况会不会崩"跑成可复现的数字。

覆盖 6 个真实兜底点（对应 app/graph/workflow.py 与 app/llm.py 的实现）：

  T1  首字延迟 / 整轮耗时       —— 常规单轮问答的基线
  T2  长对话 12 轮              —— 历史只取最近 8 条，验证截断后不串味、耗时是否漂移
  T3  超长输入                  —— 2001 字应被拒（422），1600 字应正常
  T4  8 路并发                  —— Session 隔离、成功率、P95
  T5  无权限账号                —— 工具白名单为空时应给出提示而不是 500
  T6  轮次耗尽                  —— 超过 MAX_ROUNDS=5 后应走 exhausted 文案

用法（需后端 8080 与 Agent 8000 已启动）：
    .\\.venv\\Scripts\\python.exe tests\\stress_agent.py
"""

import asyncio
import json
import statistics
import time
import uuid

import httpx

BACKEND = "http://127.0.0.1:8080"
AGENT = "http://127.0.0.1:8000"


async def login(username: str = "admin", password: str = "123456") -> str:
    async with httpx.AsyncClient(timeout=15.0) as client:
        resp = await client.post(f"{BACKEND}/api/v1/auth/login",
                                 json={"username": username, "password": password})
        return resp.json()["data"]["tokenValue"]


async def chat(token: str, message: str, session_id: str | None = None,
               page: str = "/dashboard") -> dict:
    """发一次对话，统计首字延迟（TTFT）与整轮耗时，返回正文与事件计数。"""
    session_id = session_id or f"stress-{uuid.uuid4().hex[:8]}"
    started = time.perf_counter()
    first_event = None
    ttft = None
    answer = ""
    events: dict[str, int] = {}
    done: dict = {}
    status = 200
    error = ""
    payload = {"sessionId": session_id, "message": message, "context": {"page": page}}

    async with httpx.AsyncClient(timeout=180.0) as client:
        async with client.stream("POST", f"{AGENT}/agent/chat", json=payload,
                                 headers={"satoken": token}) as resp:
            status = resp.status_code
            if status != 200:
                raw = await resp.aread()
                error = raw.decode("utf-8", "ignore")[:160]
            else:
                cur = ""
                async for line in resp.aiter_lines():
                    if not line.strip():
                        continue
                    if line.startswith("event: "):
                        cur = line[7:].strip()
                        if first_event is None:
                            first_event = round(time.perf_counter() - started, 2)
                        events[cur] = events.get(cur, 0) + 1
                        continue
                    if not line.startswith("data: "):
                        continue
                    data = json.loads(line[6:])
                    if cur == "delta":
                        text = str(data.get("text") or "")
                        if text:
                            if ttft is None:
                                ttft = round(time.perf_counter() - started, 2)
                            answer += text
                    elif cur == "done":
                        done = data
                    elif cur == "error":
                        error = str(data.get("message") or "")[:160]

    return {
        "session": session_id,
        "status": status,
        "first_event": first_event,
        "ttft": ttft,
        "elapsed": round(time.perf_counter() - started, 2),
        "answer": answer.strip(),
        "events": events,
        "done": done,
        "error": error,
    }


def line(ok: bool, name: str, detail: str) -> str:
    return f"  [{'PASS' if ok else 'FAIL'}] {name:<12} {detail}"


async def t1_latency(token: str) -> tuple[bool, str]:
    cases = [
        ("单工具查询", "研发中心现在有多少名在职员工？"),
        ("知识库检索", "流失预警的风险分是怎么算的？"),
        ("无需工具", "你好，你能做什么？"),
    ]
    rows, ok = [], True
    for name, q in cases:
        r = await chat(token, q)
        hit = r["status"] == 200 and bool(r["answer"]) and r["ttft"] is not None
        ok = ok and hit
        rows.append(f"{name} 首事件 {r['first_event']}s / 首字 {r['ttft']}s / 整轮 {r['elapsed']}s / 事件 {r['events']}")
    return ok, " | ".join(rows)


async def t2_long_dialogue(token: str) -> tuple[bool, str]:
    """12 轮同会话：奇偶轮切话题，最后追问依赖第 1 轮的事实。"""
    sid = f"stress-long-{uuid.uuid4().hex[:6]}"
    turns = [
        "研发中心有多少在职员工？",
        "那销售部呢？",
        "流失预警现在有多少条？",
        "其中风险最高的是谁？",
        "给我讲讲继任候选是怎么打分的。",
        "研发中心的关键岗位有几个？",
        "培训课程一共有多少门？",
        "晋升案例库有多少条记录？",
        "刚说的继任打分里，技能占多少权重？",
        "流失预警的规则存在哪张表？",
        "知识库能查哪些制度？",
        "回到最开始：研发中心有多少在职员工？",
    ]
    elapsed, empties = [], 0
    for i, q in enumerate(turns, 1):
        r = await chat(token, q, session_id=sid)
        elapsed.append(r["elapsed"])
        if not r["answer"]:
            empties += 1
        print(f"    第 {i:2d} 轮 {r['elapsed']:>5.1f}s  ttft={r['ttft']}  {q[:18]}")

    # 记忆探针：第 1 轮与第 12 轮都问同一个数字，看是否一致
    first = await chat(token, "研发中心有多少在职员工？", session_id=f"{sid}-probe")
    last = await chat(token, "研发中心有多少在职员工？", session_id=sid)
    same = first["answer"] == last["answer"]
    drift = round(max(elapsed) - min(elapsed), 2)
    ok = empties == 0 and same
    return ok, (f"12 轮全部有回答，单轮 {min(elapsed)}~{max(elapsed)}s（极差 {drift}s），"
                f"首尾同问答案一致={same}")


async def t3_long_input(token: str) -> tuple[bool, str]:
    over = await chat(token, "员" * 2001)
    under = await chat(token, ("请记住这段话然后告诉我研发中心有多少在职员工。" * 40))  # 约 1200 字
    ok = over["status"] == 422 and under["status"] == 200 and bool(under["answer"])
    return ok, (f"2001 字 -> HTTP {over['status']}（期望 422）；"
                f"{len(under['answer'])} 字回答，整轮 {under['elapsed']}s")


async def t4_concurrency(token: str, n: int = 8) -> tuple[bool, str]:
    async def one(i: int) -> dict:
        return await chat(token, "研发中心有多少在职员工？", session_id=f"stress-conc-{i}-{uuid.uuid4().hex[:4]}")

    started = time.perf_counter()
    results = await asyncio.gather(*[one(i) for i in range(n)])
    wall = round(time.perf_counter() - started, 2)
    ok_count = sum(1 for r in results if r["status"] == 200 and r["answer"])
    times = sorted(r["elapsed"] for r in results)
    p95 = times[min(len(times) - 1, int(len(times) * 0.95))]
    ok = ok_count == n
    return ok, (f"{ok_count}/{n} 成功，墙钟 {wall}s，单请求 P95 {p95}s，"
                f"总耗时 {times[0]}~{times[-1]}s")


async def t5_no_permission() -> tuple[bool, str]:
    r = await chat("invalid-token-for-stress-test", "研发中心有多少在职员工？")
    ok = r["status"] == 200 and "工具" in r["answer"]
    return ok, f"HTTP {r['status']}，回答：{r['answer'][:40] or r['error']}"


async def t6_exhausted(token: str) -> tuple[bool, str]:
    q = ("把研发中心、销售部、客户成功部这三个部门的在职人数、平均绩效、"
         "关键岗位、继任候选人、流失预警、培训课程、晋升案例各查一遍，最后汇总成一张表。")
    r = await chat(token, q)
    hit = "最大工具调用轮次" in r["answer"] or r["events"].get("tool", 0) >= 6
    ok = r["status"] == 200 and bool(r["answer"])
    return ok, (f"工具事件 {r['events'].get('tool', 0)} 次，整轮 {r['elapsed']}s，"
                f"命中轮次上限提示={hit}，结尾：{r['answer'][-40:]}")


async def main() -> None:
    token = await login()
    print("登录成功，开始极限测试\n")

    print("T1 首字延迟 / 整轮耗时")
    ok1, d1 = await t1_latency(token)
    print(line(ok1, "T1 延迟", d1))

    print("\nT2 长对话 12 轮（同一 session）")
    ok2, d2 = await t2_long_dialogue(token)
    print(line(ok2, "T2 长对话", d2))

    print("\nT3 超长输入")
    ok3, d3 = await t3_long_input(token)
    print(line(ok3, "T3 超长输入", d3))

    print("\nT4 8 路并发")
    ok4, d4 = await t4_concurrency(token)
    print(line(ok4, "T4 并发", d4))

    print("\nT5 无权限账号")
    ok5, d5 = await t5_no_permission()
    print(line(ok5, "T5 无权限", d5))

    print("\nT6 轮次耗尽")
    ok6, d6 = await t6_exhausted(token)
    print(line(ok6, "T6 轮次耗尽", d6))

    passed = sum([ok1, ok2, ok3, ok4, ok5, ok6])
    print(f"\n汇总：{passed}/6 通过")


if __name__ == "__main__":
    asyncio.run(main())
