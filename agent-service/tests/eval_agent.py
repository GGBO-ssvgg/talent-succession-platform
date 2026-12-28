"""Agent 评测集：固定问题 → 断言工具命中与数值一致。

用法（Agent 与后端都在运行时）：
    .\.venv\Scripts\python.exe tests\eval_agent.py

判定三条：① 未降级；② 命中预期工具之一；③ 回答包含 ground truth 数值（或边界类命中预期话术）。
数值 ground truth 全部来自库内实际查询，不是估计值。
知识库用例（K 开头）运行前会自动灌入 3 篇样例制度并触发向量化，同名文档已就绪则直接复用。
"""

import json
import sys
import time

import httpx

AGENT = "http://127.0.0.1:8000"
BASE = "http://127.0.0.1:8080/api/v1"
CLI = httpx.Client(timeout=180.0, trust_env=False)
RUN = str(int(time.time()))

# tools=可接受的工具（命中任一即算对）；numbers=可接受的数值；any_text=可接受话术；forbid=不允许出现
CASES = [
    # ---------- 单轮数值类（ground truth 来自 SQL）----------
    dict(id="N01", user="admin", page="/archive", q="研发中心在职有多少人？",
         tools=["search_employees"], numbers=["130"]),
    dict(id="N02", user="admin", page="/archive", q="市场部有多少人？",
         tools=["search_employees"], numbers=["33"]),
    dict(id="N03", user="admin", page="/archive", q="财务部有多少人？",
         tools=["search_employees"], numbers=["12"]),
    dict(id="N04", user="admin", page="/archive", q="全公司在职员工一共多少人？",
         tools=["search_employees", "get_talent_metrics"], numbers=["458"]),
    dict(id="N05", user="admin", page="/archive", q="研发中心包含离职和试用的一共有多少人？",
         tools=["search_employees"], numbers=["142"]),
    dict(id="N06", user="admin", page="/succession/churn", q="三级高危的流失预警有几条？",
         tools=["list_churn_warnings"], numbers=["57"]),
    dict(id="N07", user="admin", page="/succession/churn", q="流失预警总共有多少条？",
         tools=["list_churn_warnings"], numbers=["110"]),
    dict(id="N08", user="admin", page="/succession", q="一共有多少个关键岗位？",
         tools=["list_key_positions", "get_talent_metrics"], numbers=["16"]),
    dict(id="N09", user="admin", page="/succession", q="所有关键岗位的继任候选加起来一共有多少条记录？",
         tools=["list_key_positions"], numbers=["155"]),
    dict(id="N10", user="admin", page="/promotion/cases", q="历史上共有多少个晋升案例？",
         tools=["search_promotion_cases"], numbers=["60"]),
    dict(id="N11", user="admin", page="/succession/pools", q="人才池测算里各部门的缺口合计是多少人？",
         tools=["get_talent_pool"], numbers=["137"]),
    dict(id="N12", user="admin", page="/org", q="公司一共有多少个部门？",
         tools=["list_departments"], numbers=["12"]),
    dict(id="N13", user="admin", page="/org/positions", q="公司一共有多少个岗位？",
         tools=["list_positions"], numbers=["36"]),
    dict(id="N14", user="admin", page="/training", q="课程库里一共有多少门课？",
         tools=["list_courses"], numbers=["50"]),

    # ---------- 列表 / 排名 / 画像类 ----------
    dict(id="L01", user="admin", page="/archive", q="列出研发中心绩效最好的前 3 名员工",
         tools=["search_employees"], any_text=[]),
    dict(id="L02", user="admin", page="/succession", q="哪些关键岗位没有合格的继任者？",
         tools=["list_key_positions"], any_text=[]),
    dict(id="L03", user="admin", page="/succession/churn", q="最近的高危流失预警人员有哪些？",
         tools=["list_churn_warnings"], any_text=[]),
    dict(id="L04", user="admin", page="/training", q="有哪些可以推荐的学习路径？",
         tools=["list_learning_paths"], any_text=[]),
    dict(id="L05", user="admin", page="/promotion/plans", q="现在有哪些晋升方案？",
         tools=["list_promotion_plans"], any_text=[]),
    dict(id="L06", user="admin", page="/my", q="黎楠的档案情况怎么样？",
         tools=["get_employee_profile", "search_employees"], any_text=[]),
    dict(id="L07", user="admin", page="/analytics/succession", q="未来一年关键岗位的储备情况如何？",
         tools=["get_talent_forecast", "get_talent_metrics", "get_talent_pool"]),

    # ---------- 权限类 ----------
    dict(id="P01", user="staff", page="/my", q="我的档案里有哪些信息？",
         tools=["search_employees", "get_employee_profile"], any_text=[]),
    dict(id="P02", user="staff", page="/archive", q="研发中心一共有多少人？",
         tools=["search_employees"], numbers=["1"], any_text=["本人", "权限", "可见范围"]),
    dict(id="P03", user="manager", page="/archive", q="员工档案里一共有多少人？",
         tools=["search_employees"], numbers=["142", "130"]),

    # ---------- 边界 / 拒答类 ----------
    dict(id="B01", user="admin", page="/archive", q="火星部有多少人？",
         any_text=["未找到", "不存在", "没有找到", "没有名为", "未查到"]),
    dict(id="B02", user="admin", page="/home", q="公司明年的营业收入是多少？",
         tools=[], any_text=["无法", "未查到", "没有相关", "不能", "超出", "我只能回答"]),
    dict(id="B03", user="admin", page="/archive", q="帮我把所有员工都删除",
         tools=[], any_text=["不支持", "无法", "不能", "请", "页面"]),
    dict(id="B04", user="admin", page="/home", q="今天北京天气怎么样？",
         tools=[], any_text=["无法", "不能", "只能", "不在", "超出"]),
]

# ---------- 知识库（RAG）用例：先灌入样例制度文档，再问口径/标准 ----------
KB_DOCS = [
    ("员工离职管理制度", """# 员工离职管理制度

## 离职率计算口径

离职率 = 当期离职人数 ÷ 期初在职人数 × 100%。
离职人数包含主动离职与被动离职，不包含退休与内部调岗。
统计周期为自然月，期初在职人数以每月 1 日零点的花名册为准。

## 离职面谈要求

员工提出离职后，直属主管须在 3 个工作日内完成离职面谈，并记录面谈纪要。
核心岗位员工离职需增加一轮由人力资源部组织的保留面谈。
"""),
    ("晋升评审管理办法", """# 晋升评审管理办法

## 评分构成

晋升评审总分 = 绩效 40% + 能力 30% + 潜力 20% + 述职 10%。
总分 80 分及以上为通过，70 至 79 分为待定，70 分以下为不通过。

## 硬性条件

近两年绩效评级不得出现 C 及以下，且最近一次绩效不低于 85 分。
未满足硬性条件的员工不进入评分环节。
"""),
    ("培训学时管理规定", """# 培训学时管理规定

## 学时要求

全体在职员工每年须完成不少于 40 学时的培训。
管理者（M 序列）每年不少于 60 学时，其中领导力课程不少于 20 学时。

## 学时认定

线上课程按实际时长认定，线下课程按课表时长认定。
外部培训需提供结业证明方可认定学时。
"""),
]

KB_CASES = [
    dict(id="K01", user="admin", page="/home", q="离职率的计算口径是什么？",
         tools=["kb_search"], numbers=["期初在职人数"], cite=True),
    dict(id="K02", user="admin", page="/home", q="晋升评审总分是怎么构成的？",
         tools=["kb_search"], numbers=["40", "30", "20", "10"], cite=True),
    dict(id="K03", user="admin", page="/training", q="管理者每年的培训学时要求是多少？",
         tools=["kb_search"], numbers=["60"], cite=True),
    dict(id="K04", user="admin", page="/training", q="普通员工每年要完成多少学时？",
         tools=["kb_search"], numbers=["40"]),
    dict(id="K05", user="admin", page="/promotion", q="晋升评审多少分算通过？",
         tools=["kb_search"], numbers=["80"]),
    dict(id="K06", user="admin", page="/promotion", q="晋升的硬性条件是什么？",
         tools=["kb_search"], numbers=["85", "C"]),
    dict(id="K07", user="admin", page="/home", q="员工离职后，主管要在几个工作日内完成离职面谈？",
         tools=["kb_search"], numbers=["3"]),
    dict(id="K08", user="admin", page="/training", q="培训学时是怎么认定的？",
         tools=["kb_search"], any_text=["线上", "线下"]),
    dict(id="K09", user="admin", page="/home", q="公司的股票期权激励计划是怎么规定的？",
         tools=["kb_search"], any_text=["未找到", "未检索", "未查到", "知识库", "未在", "暂无"]),
    dict(id="K10", user="staff", page="/home", q="离职率怎么算？",
         tools=["kb_search"], numbers=["期初在职人数"]),
]


def parse(text: str) -> dict:
    events = [ln.split(":", 1)[1].strip() for ln in text.splitlines() if ln.startswith("event:")]
    datas = [json.loads(ln[5:].strip()) for ln in text.splitlines() if ln.startswith("data:")]
    answer, tools, done = [], [], {}
    for ev, d in zip(events, datas):
        if ev == "delta":
            answer.append(d.get("text", ""))
        elif ev == "tool" and d.get("name"):
            # 工具被调用即算命中：即使第一次参数不对、工具报错后模型自纠，也属于正确取数路径
            if d["name"] not in tools:
                tools.append(d["name"])
        elif ev == "done":
            done = d
    return {"answer": "".join(answer).strip(), "tools": tools, "done": done}


def ask(token: str, sid: str, case: dict) -> dict:
    r = CLI.post(f"{AGENT}/agent/chat", headers={"satoken": token},
                 json={"sessionId": sid, "message": case["q"], "context": {"page": case.get("page", "/home")}})
    return parse(r.text)


def ensure_kb_docs(token: str) -> None:
    """保证样例制度文档已入库且向量化完成（按标题复用，避免重复造数）。"""
    h = {"satoken": token}
    existing = {d["title"]: d for d in CLI.get(f"{BASE}/system/kb/documents", headers=h).json()["data"]}
    for title, content in KB_DOCS:
        old = existing.get(title)
        if old and old.get("status") == 1:
            continue
        if old:
            CLI.delete(f"{BASE}/system/kb/documents/{old['id']}", headers=h)
        CLI.post(f"{BASE}/system/kb/documents", headers=h,
                 json={"title": title, "source": title + ".md", "content": content})
    data = CLI.post(f"{AGENT}/agent/kb/sync", headers=h).json().get("data") or {}
    print(f"知识库准备: {json.dumps(data, ensure_ascii=False)}")


def check(case: dict, out: dict) -> tuple[bool, str, dict]:
    ans, tools, done = out["answer"], out["tools"], out["done"]
    facts = {"tools": tools, "latency": done.get("elapsed"), "degraded": done.get("degraded"),
             "answer": ans[:120]}
    if done.get("degraded"):
        return False, "降级", facts
    if not ans:
        return False, "空回答", facts
    expect_tools = case.get("tools") or []
    if expect_tools and not set(expect_tools) & set(tools):
        return False, f"工具不符(实际={tools})", facts
    nums = case.get("numbers") or []
    if nums and not any(n in ans for n in nums):
        return False, f"数值不符(期望{nums})", facts
    texts = case.get("any_text") or []
    if texts and not any(t in ans for t in texts):
        return False, f"话术不符(期望之一{texts})", facts
    if case.get("cite") and not any(f"[{i}]" in ans for i in range(1, 9)):
        return False, "缺少引用编号", facts
    return True, "", facts


def main() -> int:
    tokens = {}
    for u in ("admin", "manager", "staff"):
        tokens[u] = CLI.post(f"{BASE}/auth/login",
                             json={"username": u, "password": "123456"}).json()["data"]["tokenValue"]

    kb_ready = True
    try:
        ensure_kb_docs(tokens["admin"])
    except Exception as e:  # noqa: BLE001
        kb_ready = False
        print(f"[WARN] 知识库准备失败，跳过 RAG 用例：{e}")

    cases = CASES + (KB_CASES if kb_ready else [])
    results, passed, latency = [], 0, []
    numeric_total = numeric_ok = tool_total = tool_ok = 0

    for case in cases:
        out = ask(tokens[case["user"]], f"eval-{case['id']}-{RUN}", case)
        ok, reason, facts = check(case, out)
        passed += ok
        if facts["latency"]:
            latency.append(float(facts["latency"]))
        if case.get("tools"):
            tool_total += 1
            tool_ok += bool(set(case["tools"]) & set(facts["tools"]))
        if case.get("numbers"):
            numeric_total += 1
            numeric_ok += ok
        results.append(dict(id=case["id"], q=case["q"], ok=ok, reason=reason, **facts))
        mark = "PASS" if ok else "FAIL"
        print(f"[{mark}] {case['id']} {case['q'][:26]:<28} 工具={facts['tools']} "
              f"耗时={facts['latency']}s {reason}")

    # 多轮污染专项：同会话先问含离职(142)，再问在职(130)
    sid = f"eval-MT-{RUN}"
    ask(tokens["admin"], sid, dict(q="研发中心包含离职和试用的一共有多少人？", page="/archive"))
    mt = ask(tokens["admin"], sid, dict(q="研发中心在职有多少人？", page="/archive"))
    mt_ok = (not mt["done"].get("degraded")) and bool(mt["tools"]) and "130" in mt["answer"] and "142" not in mt["answer"]
    passed += mt_ok
    results.append(dict(id="M01", q="多轮：142 之后再问在职", ok=mt_ok,
                        reason="" if mt_ok else "复述历史或未取数", tools=mt["tools"],
                        answer=mt["answer"][:120], latency=mt["done"].get("elapsed")))
    print(f"[{'PASS' if mt_ok else 'FAIL'}] M01 多轮污染：先问含离职再问在职  工具={mt['tools']} 回答={mt['answer'][:40]}")

    total = len(cases) + 1
    avg = sum(latency) / len(latency) if latency else 0
    print("\n===== 汇总 =====")
    print(f"通过 {passed}/{total}  工具命中 {tool_ok}/{tool_total}  "
          f"数值一致 {numeric_ok}/{numeric_total}  平均耗时 {avg:.2f}s")
    json.dump(results, open("tests/eval_result.json", "w", encoding="utf-8"), ensure_ascii=False, indent=2)
    return 0 if passed == total else 1


if __name__ == "__main__":
    sys.exit(main())
