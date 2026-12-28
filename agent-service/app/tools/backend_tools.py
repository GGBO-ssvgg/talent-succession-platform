"""Agent 工具实现：全部通过后端接口取数，带当前用户 token。

原则：工具只读、不做写操作；返回给模型的 JSON 已裁剪字段，避免上下文爆炸。
"""

import asyncio
import logging
from typing import Any

import httpx

from ..config import settings
from .registry import registry

logger = logging.getLogger(__name__)


async def _get(path: str, params: dict[str, Any] | None, ctx: dict[str, Any]) -> Any:
    token = ctx.get("token")
    if not token:
        raise PermissionError("缺少用户凭证，无法查询业务数据")
    headers = {"satoken": token}
    url = settings.backend_base_url.rstrip("/") + path
    # 去掉 None 与空串：后端布尔/数值参数收到 "view=" 这类空值会报类型转换失败
    clean = {k: v for k, v in (params or {}).items() if v is not None and v != ""}
    async with httpx.AsyncClient(timeout=10.0) as client:
        resp = await client.get(url, params=clean, headers=headers)
    body = resp.json()
    if body.get("code") != 0:
        raise RuntimeError(body.get("msg") or f"后端返回 {resp.status_code}")
    return body.get("data")


def _append_note(data: Any, note: str) -> Any:
    """把口径说明追加到 summary.scopeNote，模型比读系统提示更容易照着转述。"""
    if not isinstance(data, dict):
        return data
    summary = data.get("summary")
    if isinstance(summary, dict):
        old = summary.get("scopeNote")
        return {**data, "summary": {**summary, "scopeNote": f"{old}；{note}" if old else note}}
    old = data.get("scopeNote")
    return {**data, "scopeNote": f"{old}；{note}" if old else note}


def _with_scope_note(data: Any, ctx: dict[str, Any]) -> Any:
    """给"只能看本人"的账号补一条数据范围说明。

    这类账号查部门人数只会得到 1，模型极易答成"研发中心只有 1 人"；
    把说明写进 summary，模型才会按提示词规则 17 转述口径。
    """
    perms = set(ctx.get("permissions") or [])
    if "employee:list" in perms:
        return data
    return _append_note(
        data, "当前账号仅可查看本人数据，该总数不是全公司或全部门口径，回答必须说明这一点")


def _truncate(value: Any, limit: int = 200) -> Any:
    """长文本裁剪：工具返回只保留模型判断所需的部分，避免上下文膨胀。"""
    if value is None:
        return None
    text = str(value)
    return text if len(text) <= limit else text[:limit] + "…"


def _score(value: Any) -> float:
    try:
        return float(value)
    except (TypeError, ValueError):
        return 0.0


def _wrap(summary: dict[str, Any], items: list[Any], total: int | None = None,
          **extra: Any) -> dict[str, Any]:
    """统一返回结构：summary 给结论，items 给明细，total 为过滤后总数。"""
    data: dict[str, Any] = {
        "summary": summary,
        "total": len(items) if total is None else total,
        "items": items,
    }
    data.update(extra)
    return data


RISK_LABELS = {1: "低", 2: "中", 3: "高"}
READINESS_LABELS = {"IMMEDIATE": "可立即接任", "ONE_YEAR": "1年内可接任", "TWO_YEAR": "2年内可接任"}
PATH_STATUS_LABELS = {1: "进行中", 2: "已完成", 3: "已终止"}
TASK_STATUS_LABELS = {0: "未开始", 1: "进行中", 2: "已完成"}
CHURN_LEVEL_LABELS = {1: "提示", 2: "警告", 3: "高危"}
CHURN_STATUS_LABELS = {0: "待处理", 1: "跟进中", 2: "已解除", 3: "误报"}


@registry.register(
    name="search_employees",
    description="按多种条件筛选员工，返回 total（命中总数）、aggregates（分组计数）与最多 10 条精简明细"
                "（含年龄 age、工龄 workYears、学历、最近绩效 latestPerf、潜力 potential、技能数 skillCount）。"
                "支持：姓名/工号、部门、岗位、职级、在职状态、性别、学历、工龄区间、年龄区间、入职日期区间、"
                "最近绩效（年度/最低分/评级）、最新潜力（最低分/等级）、技能（技能ID/最低等级/是否持证）。"
                "问“有多少人/哪个部门多”用 total 与 aggregates；问“工龄最长/最年轻/绩效最好”用 sort_by。"
                "工龄用 tenure_min / tenure_max（单位年，含边界，如工龄 8 年及以上填 tenure_min=8）；"
                "绩效与潜力均取每人最近一次，只有指定 perf_year 时才取该年度。",
    parameters={
        "type": "object",
        "properties": {
            "keyword": {"type": "string", "description": "姓名或工号关键字，可为空"},
            "dept_name": {"type": "string",
                          "description": "部门名称，如「研发中心」「市场部」。按部门筛选时优先传名称，"
                                         "工具会自动解析成部门ID，不要自己猜 dept_id"},
            "dept_id": {"type": "integer",
                        "description": "部门ID（二选一，一般传 dept_name 即可；确知真实ID时才用）"},
            "position_id": {"type": "integer", "description": "岗位ID，可为空"},
            "position_level": {"type": "string", "enum": ["P3", "P4", "P5", "P6", "M2", "M3", "M4"],
                               "description": "岗位职级"},
            "status": {"type": "integer", "description": "1 在职 / 2 试用 / 3 离职。默认只算在职(1)，一般不用填"},
            "include_inactive": {"type": "boolean",
                                 "description": "为 true 时把试用与离职员工一起统计。默认 false（只统计在职）。"
                                                "只有用户明确说“含离职/全部/历史员工”时才填 true"},
            "gender": {"type": "integer", "description": "1 男 / 2 女，可为空"},
            "education": {"type": "string", "enum": ["专科", "本科", "硕士", "博士"],
                          "description": "学历"},
            "tenure_min": {"type": "number", "description": "工龄下限（年），含"},
            "tenure_max": {"type": "number", "description": "工龄上限（年），含"},
            "age_min": {"type": "integer", "description": "年龄下限，含"},
            "age_max": {"type": "integer", "description": "年龄上限，含"},
            "hire_date_min": {"type": "string", "description": "入职日期下限，格式 yyyy-MM-dd"},
            "hire_date_max": {"type": "string", "description": "入职日期上限，格式 yyyy-MM-dd"},
            "perf_year": {"type": "integer", "description": "绩效年度，如 2024；不填取每人最近一次"},
            "perf_min_score": {"type": "number", "description": "绩效最低分，含"},
            "perf_rating": {"type": "string", "enum": ["S", "A", "B", "C", "D"],
                            "description": "绩效评级"},
            "potential_min_score": {"type": "number", "description": "潜力最低分，含"},
            "potential_level": {"type": "string", "enum": ["高潜", "中潜", "一般"],
                                "description": "潜力等级"},
            "skill_id": {"type": "integer", "description": "技能ID；问“谁会某技能”时填"},
            "skill_min_level": {"type": "integer", "description": "技能最低等级 1~5"},
            "certified_only": {"type": "boolean", "description": "是否要求持证"},
            "sort_by": {
                "type": "string",
                "enum": ["id", "work_years", "age", "perf", "potential"],
                "description": "排序字段；问“最长/最年轻/绩效最好”时必填",
            },
            "sort_order": {"type": "string", "enum": ["asc", "desc"], "description": "升降序，默认 desc"},
            "group_by": {
                "type": "string",
                "enum": ["dept", "tenure", "status", "education", "age"],
                "description": "分组统计维度：dept 部门、tenure 工龄段、status 状态、education 学历、age 年龄段",
            },
            "limit": {"type": "integer", "description": "明细条数 1-10，默认 10"},
            "view": {
                "type": "boolean",
                "description": "是否在界面生成明细卡片。用户说“列出/展示/看看名单/表格”时填 true；"
                               "只问数量、比例、分布时不要填。填 true 后明细由前端单独加载，不占用对话上下文",
            },
        },
    },
    permission=("employee:list", "employee:self"),
    owner="数据底座",
)
async def search_employees(ctx: dict[str, Any], keyword: str = "", dept_name: str = "",
                           dept_id: int | None = None,
                           position_id: int | None = None, position_level: str | None = None,
                           status: int | None = None, include_inactive: bool = False,
                           gender: int | None = None,
                           education: str | None = None,
                           tenure_min: float | None = None, tenure_max: float | None = None,
                           age_min: int | None = None, age_max: int | None = None,
                           hire_date_min: str | None = None, hire_date_max: str | None = None,
                           perf_year: int | None = None, perf_min_score: float | None = None,
                           perf_rating: str | None = None,
                           potential_min_score: float | None = None, potential_level: str | None = None,
                           skill_id: int | None = None, skill_min_level: int | None = None,
                           certified_only: bool | None = None,
                           sort_by: str | None = None, sort_order: str | None = None,
                           group_by: str | None = None, limit: int = 10,
                           view: bool = False) -> Any:
    # 部门名 → 部门ID 在工具层解析：模型不擅长记 ID，硬猜会得到空结果并误答"没有数据"
    if dept_name and not dept_id:
        rows = await _get("/api/v1/agent/tools/departments", None, ctx) or []
        want = dept_name.strip()
        exact = [r for r in rows
                 if str(r.get("deptName") or r.get("name") or "").strip() == want]
        fuzzy = exact or [r for r in rows
                          if want.lower() in str(r.get("deptName") or r.get("name") or "").lower()]
        if not fuzzy:
            names = "、".join(str(r.get("deptName") or r.get("name")) for r in rows[:12])
            raise RuntimeError(f"未找到部门「{want}」。可用部门有：{names}")
        dept_id = fuzzy[0].get("id")
    # 默认口径落在工具侧而不是提示词：模型（尤其小模型）经常忘记带 status
    if status is None and not include_inactive:
        status = 1
    # 模型会传 limit=0 之类的非法值，导致后端返回空列表并误答"没有数据"
    limit = max(1, min(int(limit or 10), 10))
    data = await _get("/api/v1/agent/tools/employees",
                      {"keyword": keyword or None, "deptId": dept_id, "positionId": position_id,
                       "positionLevel": position_level, "status": status, "gender": gender,
                       "education": education,
                       "tenureMin": tenure_min, "tenureMax": tenure_max,
                       "ageMin": age_min, "ageMax": age_max,
                       "hireDateMin": hire_date_min, "hireDateMax": hire_date_max,
                       "perfYear": perf_year, "perfMinScore": perf_min_score,
                       "perfRating": perf_rating,
                       "potentialMinScore": potential_min_score,
                       "potentialLevel": potential_level,
                       "skillId": skill_id, "skillMinLevel": skill_min_level,
                       "certifiedOnly": certified_only,
                       "sortBy": sort_by, "sortOrder": sort_order,
                       "groupBy": group_by, "limit": limit, "view": "true" if view else None}, ctx)
    if include_inactive:
        # 多轮追问时模型会沿用上一轮的“含离职”参数，把 142 当成在职人数答出去
        data = _append_note(
            data, "本次统计包含离职与试用员工，口径为全量；用户问在职人数时不得引用该数字，"
                  "请改用 status=1 或不传 include_inactive 重新查询")
    return _with_scope_note(data, ctx)


@registry.register(
    name="get_employee_profile",
    description="查询单个员工的完整画像：基础信息（含出生日期与年龄）、技能等级、最近年度绩效、最新潜力评估。"
                "已知 employee_id 就直接传；只给了姓名时传 name，工具会自动解析成 ID；"
                "员工自助场景留空表示查本人。**禁止猜测 employee_id（如 123456）**，只有姓名就传 name。"
                "若存在多个同名员工，工具会返回候选清单，此时必须请用户确认是哪一位，"
                "**禁止回答“查不到此人”或“该员工不存在”**",
    parameters={
        "type": "object",
        "properties": {
            "employee_id": {"type": "integer", "description": "员工ID；已知时传入"},
            "name": {"type": "string", "description": "员工姓名；只有姓名、没有ID时传入，工具会自动匹配"},
        },
    },
    permission=("employee:list", "employee:self"),
    owner="数据底座",
)
async def get_employee_profile(ctx: dict[str, Any], employee_id: int | None = None,
                               name: str | None = None) -> Any:
    # 模型手上往往只有姓名：只认 ID 时它会连试两次都落空，然后把"我没查到"说成"此人不存在"
    if not employee_id and name:
        rows = await _get("/api/v1/agent/tools/employees",
                          {"keyword": name.strip(), "limit": 10}, ctx) or {}
        records = rows.get("records") or []
        exact = [r for r in records if str(r.get("name") or "").strip() == name.strip()]
        if not exact:
            raise RuntimeError(f"未找到姓名为「{name}」的员工，请确认姓名是否正确")
        if len(exact) > 1:
            brief = "；".join(
                f"{r.get('name')}（employee_id={r.get('id')}，{r.get('deptName') or '未知部门'}，"
                f"{r.get('positionName') or '未知岗位'}）" for r in exact
            )
            raise RuntimeError(f"存在 {len(exact)} 位同名员工：{brief}。"
                               f"请向用户确认是哪一位，再按 employee_id 查询")
        employee_id = exact[0].get("id")
    target = employee_id or ctx.get("employee_id")
    if not target:
        raise RuntimeError("当前账号未绑定员工档案，无法查询本人画像")
    try:
        return await _get(f"/api/v1/agent/tools/employees/{target}/profile", None, ctx)
    except RuntimeError as e:
        # ID 查不到时给出可执行的自纠路径，否则模型会把"ID 编错了"答成"这个人不存在"
        raise RuntimeError(
            f"{e}。若你手上只有员工姓名，请不要猜测 employee_id，改用 name 参数重新调用本工具"
        ) from None


@registry.register(
    name="list_key_positions",
    description="列出【关键岗位】及其候选人数、最高候选分、风险等级，返回 summary 与最多 20 条明细。"
                "支持按岗位名称关键词、部门ID、风险等级（1低 2中 3高）、是否有候选过滤。"
                "问“哪些岗位没有接班人/没有合格继任者”用 has_candidate=false；问“风险最高”用 risk_level=3。"
                "这是岗位维度，不是员工流失预警；员工预警请用 list_churn_warnings",
    parameters={
        "type": "object",
        "properties": {
            "keyword": {"type": "string", "description": "岗位名称关键词，可为空"},
            "dept_id": {"type": "integer", "description": "部门ID，可为空"},
            "risk_level": {"type": "integer", "enum": [1, 2, 3],
                           "description": "继任风险等级：1低 2中 3高"},
            "has_candidate": {"type": "boolean", "description": "true 只看有候选的岗位；false 只看没有候选的岗位"},
            "limit": {"type": "integer", "description": "明细条数 1-30，默认 20"},
        },
    },
    permission="succession:list",
    owner="梯队风险",
)
async def list_key_positions(ctx: dict[str, Any], keyword: str = "", dept_id: int | None = None,
                             risk_level: int | None = None, has_candidate: bool | None = None,
                             limit: int = 20) -> Any:
    rows = await _get("/api/v1/agent/tools/key-positions", None, ctx) or []
    if keyword:
        kw = keyword.strip().lower()
        rows = [r for r in rows if kw in str(r.get("positionName") or "").lower()]
    if dept_id is not None:
        rows = [r for r in rows if r.get("deptId") == dept_id]
    if risk_level is not None:
        rows = [r for r in rows if r.get("riskLevel") == risk_level]
    if has_candidate is not None:
        rows = [r for r in rows if (int(r.get("candidateCount") or 0) > 0) == has_candidate]
    total = len(rows)
    rows.sort(key=lambda r: (-_score(r.get("riskLevel")), -_score(r.get("bestScore"))))
    scores = [_score(r.get("bestScore")) for r in rows if r.get("bestScore") is not None]
    summary = {
        "total": total,
        "candidateTotal": sum(int(r.get("candidateCount") or 0) for r in rows),
        "highRisk": sum(1 for r in rows if r.get("riskLevel") == 3),
        "noCandidate": sum(1 for r in rows if int(r.get("candidateCount") or 0) == 0),
        "avgBestScore": round(sum(scores) / len(scores), 1) if scores else None,
    }
    items = rows[:max(1, min(limit, 30))]
    for item in items:
        item["riskLabel"] = RISK_LABELS.get(item.get("riskLevel"), "未知")
    return _wrap(summary, items, total=total)


@registry.register(
    name="get_succession_candidates",
    description="查询某关键岗位的继任候选排名，含匹配/绩效/潜力/总分、就绪度中文标签与缺口说明。"
                "就绪度 readiness：IMMEDIATE 可立即接任、ONE_YEAR 1年内可接任、TWO_YEAR 2年内可接任。"
                "返回 summary（各就绪度人数与最高分）与最多 20 条按排名排序的明细",
    parameters={
        "type": "object",
        "properties": {
            "key_position_id": {"type": "integer", "description": "关键岗位ID"},
            "limit": {"type": "integer", "description": "明细条数 1-30，默认 20"},
        },
        "required": ["key_position_id"],
    },
    permission="succession:list",
    owner="梯队风险",
)
async def get_succession_candidates(ctx: dict[str, Any], key_position_id: int,
                                    limit: int = 20) -> Any:
    rows = await _get(f"/api/v1/agent/tools/key-positions/{key_position_id}/candidates", None, ctx) or []
    rows.sort(key=lambda r: (int(r.get("rankNo") or 999), -_score(r.get("totalScore"))))
    scores = [_score(r.get("totalScore")) for r in rows if r.get("totalScore") is not None]
    summary = {
        "keyPositionId": key_position_id,
        "positionName": rows[0].get("positionName") if rows else None,
        "total": len(rows),
        "immediate": sum(1 for r in rows if r.get("readiness") == "IMMEDIATE"),
        "oneYear": sum(1 for r in rows if r.get("readiness") == "ONE_YEAR"),
        "twoYear": sum(1 for r in rows if r.get("readiness") == "TWO_YEAR"),
        "bestScore": max(scores) if scores else None,
    }
    items = rows[:max(1, min(limit, 30))]
    for item in items:
        item["readinessLabel"] = READINESS_LABELS.get(item.get("readiness"), "未知")
        item["reason"] = _truncate(item.get("reason"), 120)
    return _wrap(summary, items, total=len(rows))


@registry.register(
    name="list_churn_warnings",
    description="查询【员工流失预警】清单，返回 summary（总数、各等级分布、待处理数、按部门分布 byDept）与最多 20 条明细。"
                "支持按预警等级（1提示 2警告 3高危）、处理状态（0待处理 1跟进中 2已解除 3误报）、部门名称过滤。"
                "问“预警集中在哪些部门/哪个部门最多”直接读 summary.byDept 与 summary.highRiskByDept，一次调用即可，"
                "禁止逐部门修改 dept_name 反复调用；items 仅为样例，不代表全量。"
                "注意：这是员工个体的流失预警；与 get_talent_metrics 的 riskDist（关键岗位继任风险）不是同一件事，不要混用",
    parameters={
        "type": "object",
        "properties": {
            "level": {"type": "integer", "enum": [1, 2, 3], "description": "预警等级，可省略"},
            "status": {"type": "integer", "enum": [0, 1, 2, 3], "description": "处理状态，可省略"},
            "dept_name": {"type": "string", "description": "部门名称关键词；只在用户明确指定某个部门时填，查全公司分布不要填"},
            "limit": {"type": "integer", "description": "明细条数 1-30，默认 20"},
        },
    },
    permission="churn:list",
    owner="梯队风险",
)
async def list_churn_warnings(ctx: dict[str, Any], level: int | None = None,
                              status: int | None = None, dept_name: str = "",
                              limit: int = 20) -> Any:
    rows = await _get("/api/v1/agent/tools/churn-warnings", {"level": level}, ctx) or []
    if status is not None:
        rows = [r for r in rows if r.get("handleStatus") == status]
    if dept_name:
        kw = dept_name.strip().lower()
        rows = [r for r in rows if kw in str(r.get("deptName") or "").lower()]
    by_level = {str(lv): sum(1 for r in rows if r.get("warningLevel") == lv) for lv in (1, 2, 3)}
    by_dept: dict[str, int] = {}
    high_risk_by_dept: dict[str, int] = {}
    for r in rows:
        name = str(r.get("deptName") or "未归属部门")
        by_dept[name] = by_dept.get(name, 0) + 1
        if r.get("warningLevel") == 3:
            high_risk_by_dept[name] = high_risk_by_dept.get(name, 0) + 1
    by_dept = dict(sorted(by_dept.items(), key=lambda kv: kv[1], reverse=True))
    high_risk_by_dept = dict(sorted(high_risk_by_dept.items(), key=lambda kv: kv[1], reverse=True))
    summary = {
        "total": len(rows),
        "byLevel": by_level,
        "unhandled": sum(1 for r in rows if r.get("handleStatus") == 0),
        "byDept": by_dept,
        "highRiskByDept": high_risk_by_dept,
    }
    items = rows[:max(1, min(limit, 30))]
    for item in items:
        item["warningLabel"] = CHURN_LEVEL_LABELS.get(item.get("warningLevel"), "未知")
        item["statusLabel"] = CHURN_STATUS_LABELS.get(item.get("handleStatus"), "未知")
        item["triggerDesc"] = _truncate(item.get("triggerDesc"), 150)
    return _wrap(summary, items, total=len(rows))


@registry.register(
    name="get_talent_metrics",
    description="查询人才梯队健康度指标：在职人数、梯队完整度、储备充足率、风险占比、流失率、入职率，以及部门对比与风险分布。"
                "注意口径：metrics.highWarningCount 是【员工流失预警】条数；riskDist 是【关键岗位继任风险】等级分布，"
                "统计对象是关键岗位不是员工，两者不可混用",
    parameters={"type": "object", "properties": {}},
    permission="dashboard:view",
    owner="分析平台",
)
async def get_talent_metrics(ctx: dict[str, Any]) -> Any:
    return await _get("/api/v1/agent/tools/metrics", None, ctx)


@registry.register(
    name="search_promotion_cases",
    description="检索历史晋升案例，返回 summary（总数、涉及年度、结果分布）与最多 10 条明细。"
                "支持按岗位ID、决策年度、决策结果（如“通过/未通过”）和关键词过滤。"
                "用于回答“有没有类似晋升案例”“过去类似情况怎么定”",
    parameters={
        "type": "object",
        "properties": {
            "keyword": {"type": "string", "description": "复盘内容或标签关键词，可为空"},
            "target_position_id": {"type": "integer", "description": "目标岗位ID，可为空"},
            "decision_year": {"type": "integer", "description": "决策年度，如 2024"},
            "decision_result": {"type": "string", "description": "决策结果，如 通过 / 未通过"},
            "limit": {"type": "integer", "description": "明细条数 1-20，默认 10"},
        },
    },
    permission="promotion:case",
    owner="培育决策",
)
async def search_promotion_cases(ctx: dict[str, Any], keyword: str = "",
                                 target_position_id: int | None = None,
                                 decision_year: int | None = None,
                                 decision_result: str = "", limit: int = 10) -> Any:
    rows = await _get("/api/v1/agent/tools/promotion-cases", {"keyword": keyword or None}, ctx) or []
    if target_position_id is not None:
        rows = [r for r in rows if r.get("targetPositionId") == target_position_id]
    if decision_year is not None:
        rows = [r for r in rows if r.get("decisionYear") == decision_year]
    if decision_result:
        rows = [r for r in rows if decision_result in str(r.get("decisionResult") or "")]
    rows.sort(key=lambda r: -_score(r.get("decisionYear")))
    summary = {
        "total": len(rows),
        "years": sorted({r.get("decisionYear") for r in rows if r.get("decisionYear")}, reverse=True),
        "results": sorted({str(r.get("decisionResult")) for r in rows if r.get("decisionResult")}),
    }
    items = rows[:max(1, min(limit, 20))]
    for item in items:
        item["reviewNote"] = _truncate(item.get("reviewNote"), 200)
        item["candidateProfile"] = _truncate(item.get("candidateProfile"), 120)
    return _wrap(summary, items, total=len(rows))


# ---------------------------------------------------------------------------
# 总览 / 我的工作台 / 员工档案 / 技能树 / 梯队 / 流失 / 培训 / 晋升 页面补强工具
# ---------------------------------------------------------------------------

METRIC_ALIASES = {
    "churn_rate": "OUTFLOW", "churn": "OUTFLOW", "turnover": "OUTFLOW",
    "流失率": "OUTFLOW", "流失": "OUTFLOW", "流出": "OUTFLOW",
    "inflow_rate": "INFLOW", "入职率": "INFLOW", "流入": "INFLOW",
    "inflow": "INFLOW", "outflow": "OUTFLOW",
}


@registry.register(
    name="get_talent_forecast",
    description="查询人才指标趋势预测，返回 summary（指标集合、各指标最新预测值 latestByMetric）与预测点明细。"
                "指标只有 INFLOW（流入人数）与 OUTFLOW（流出/流失人数）两类；metric_code 支持别名 churn_rate（自动映射 OUTFLOW）。"
                "数据按【年】统计，没有季度粒度，回答“未来几个季度”时必须说明实际是年度预测；forecast=true 表示预测值。"
                "当前快照请用 get_talent_metrics，不要把预测值当现状",
    parameters={
        "type": "object",
        "properties": {
            "dept_id": {"type": "integer", "description": "部门ID，可为空表示全局"},
            "metric_code": {"type": "string", "description": "指标代码 INFLOW / OUTFLOW（问流失率填 churn_rate 亦可）；不填返回全部指标"},
            "limit": {"type": "integer", "description": "预测点条数 1-24，默认 12"},
        },
    },
    permission="forecast:view",
    owner="分析平台",
)
async def get_talent_forecast(ctx: dict[str, Any], dept_id: int | None = None,
                              metric_code: str = "", limit: int = 12) -> Any:
    rows = await _get("/api/v1/agent/tools/forecast", {"deptId": dept_id}, ctx) or []
    requested = metric_code.strip()
    resolved = METRIC_ALIASES.get(requested.lower()) or METRIC_ALIASES.get(requested) or requested.upper()
    matched = True
    if requested:
        rows = [r for r in rows if str(r.get("metricCode") or "").upper() == resolved]
        if not rows:
            # 指标名不可识别时不返回空结果，改为全量并明确告知，避免模型换参数反复重试
            matched = False
            rows = await _get("/api/v1/agent/tools/forecast", {"deptId": dept_id}, ctx) or []
    total = len(rows)
    items = rows[-max(1, min(limit, 24)):] if rows else []
    latest_by_metric: dict[str, Any] = {}
    for r in rows:
        code = r.get("metricCode")
        if code and (code not in latest_by_metric
                     or str(r.get("period")) > str(latest_by_metric[code].get("period"))):
            latest_by_metric[code] = {"period": r.get("period"), "value": r.get("value"),
                                      "forecast": r.get("forecast")}
    forecast_rows = [r for r in items if r.get("forecast")]
    return _wrap(
        {
            "deptId": dept_id,
            "metricCodes": sorted({r.get("metricCode") for r in rows if r.get("metricCode")}),
            "latestByMetric": latest_by_metric,
            "pointCount": total,
            "periodType": "year",
            "forecastPointCount": len(forecast_rows),
            "requestedMetric": requested or None,
            "metricMatched": matched,
            "note": "预测按年统计，接口无季度粒度；forecast=true 为预测值",
        },
        items,
        total=total,
    )


@registry.register(
    name="list_departments",
    description="查询部门字典（id、名称、上级部门），用于把“研发部”等名称映射为 dept_id。"
                "用户只说部门名称而工具需要 dept_id 时，先调用本工具",
    parameters={
        "type": "object",
        "properties": {"keyword": {"type": "string", "description": "部门名称关键词，可为空"}},
    },
    permission="employee:list",
    owner="数据底座",
)
async def list_departments(ctx: dict[str, Any], keyword: str = "") -> Any:
    rows = await _get("/api/v1/agent/tools/departments", None, ctx) or []
    if keyword:
        kw = keyword.strip().lower()
        rows = [r for r in rows
                if kw in str(r.get("deptName") or r.get("name") or "").lower()]
    items = [
        {"id": r.get("id"), "name": r.get("deptName") or r.get("name"),
         "parentId": r.get("parentId")}
        for r in rows[:30]
    ]
    return _wrap({"total": len(rows)}, items, total=len(rows))


@registry.register(
    name="list_positions",
    description="查询岗位字典（id、岗位名称、职级、是否关键岗位），可按部门ID过滤。"
                "用户只知道岗位名称、工具却需要 position_id 时，先调用本工具",
    parameters={
        "type": "object",
        "properties": {
            "dept_id": {"type": "integer", "description": "部门ID，可为空"},
            "keyword": {"type": "string", "description": "岗位名称关键词，可为空"},
        },
    },
    permission="position:list",
    owner="数据底座",
)
async def list_positions(ctx: dict[str, Any], dept_id: int | None = None,
                         keyword: str = "") -> Any:
    rows = await _get("/api/v1/agent/tools/positions", {"deptId": dept_id}, ctx) or []
    if keyword:
        kw = keyword.strip().lower()
        rows = [r for r in rows if kw in str(r.get("positionName") or "").lower()]
    items = [
        {"id": r.get("id"), "name": r.get("positionName"), "code": r.get("positionCode"),
         "level": r.get("positionLevel"), "deptId": r.get("deptId"), "isKey": r.get("isKey")}
        for r in rows[:30]
    ]
    return _wrap({"total": len(rows), "deptId": dept_id}, items, total=len(rows))


@registry.register(
    name="search_skills",
    description="查询技能树，返回技能分类与技能（id、名称、说明、是否核心技能）。"
                "可按分类ID、关键词、是否核心过滤。注意：本工具不提供技能持有人数；"
                "问“谁会某技能/多少人会”时，拿到技能ID后必须再调用 search_employees 查询",
    parameters={
        "type": "object",
        "properties": {
            "keyword": {"type": "string", "description": "技能名称或说明关键词，可为空"},
            "category_id": {"type": "integer", "description": "技能分类ID，可为空"},
            "core_only": {"type": "boolean", "description": "true 只看核心技能"},
            "limit": {"type": "integer", "description": "明细条数 1-50，默认 30"},
        },
    },
    permission="skill:list",
    owner="数据底座",
)
async def search_skills(ctx: dict[str, Any], keyword: str = "",
                        category_id: int | None = None, core_only: bool = False,
                        limit: int = 30) -> Any:
    tree = await _get("/api/v1/agent/tools/skills", None, ctx) or []
    rows: list[dict[str, Any]] = []
    for category in tree:
        for skill in category.get("skills") or []:
            rows.append({
                "id": skill.get("id"),
                "name": skill.get("name"),
                "desc": _truncate(skill.get("desc"), 80),
                "isCore": bool(skill.get("isCore")),
                "categoryId": category.get("id"),
                "categoryName": category.get("name"),
            })
    if keyword:
        kw = keyword.strip().lower()
        rows = [r for r in rows
                if kw in str(r.get("name") or "").lower() or kw in str(r.get("desc") or "").lower()]
    if category_id is not None:
        rows = [r for r in rows if r.get("categoryId") == category_id]
    if core_only:
        rows = [r for r in rows if r.get("isCore")]
    rows.sort(key=lambda r: (not r.get("isCore"), str(r.get("name") or "")))
    items = rows[:max(1, min(limit, 50))]
    return _wrap(
        {"categoryCount": len(tree), "skillCount": len(rows),
         "coreCount": sum(1 for r in rows if r.get("isCore"))},
        items,
        total=len(rows),
    )


@registry.register(
    name="list_learning_paths",
    description="查询员工学习路径列表，返回 summary（总数、进行中/已完成数、平均进度、scope）与最多 20 条明细。"
                "employee_id 留空时：账号已绑定员工档案则查本人（scope=self），未绑定则返回当前账号可见范围内的全部路径"
                "（scope=all），此时必须说明“这不是本人路径”，禁止当成本人数据回答",
    parameters={
        "type": "object",
        "properties": {
            "employee_id": {"type": "integer", "description": "员工ID；留空表示本人"},
            "status": {"type": "integer", "enum": [1, 2, 3], "description": "路径状态，可省略"},
            "limit": {"type": "integer", "description": "明细条数 1-30，默认 20"},
        },
    },
    permission=("path:list", "path:self"),
    owner="培育决策",
)
async def list_learning_paths(ctx: dict[str, Any], employee_id: int | None = None,
                              status: int | None = None, limit: int = 20) -> Any:
    target = employee_id or ctx.get("employee_id")
    scope = "self" if target else "all"
    rows = await _get("/api/v1/agent/tools/learning-paths", {"employeeId": target}, ctx) or []
    if status is not None:
        rows = [r for r in rows if r.get("status") == status]
    progresses = [_score(r.get("progress")) for r in rows if r.get("progress") is not None]
    summary = {
        "employeeId": target,
        "scope": scope,
        "total": len(rows),
        "ongoing": sum(1 for r in rows if r.get("status") == 1),
        "completed": sum(1 for r in rows if r.get("status") == 2),
        "avgProgress": round(sum(progresses) / len(progresses), 1) if progresses else None,
    }
    note = None
    if scope == "all":
        note = "当前账号未绑定员工档案，返回的是可见范围内全部路径，不是本人路径；需要查本人时请提供姓名或工号"
    items = []
    for r in rows[:max(1, min(limit, 30))]:
        items.append({
            "id": r.get("id"), "employeeId": r.get("employeeId"),
            "employeeName": r.get("employeeName"), "deptName": r.get("deptName"),
            "targetPositionName": r.get("targetPositionName"),
            "gapSkills": _truncate(r.get("gapSkills"), 120),
            "startDate": r.get("startDate"), "endDate": r.get("endDate"),
            "progress": r.get("progress"), "status": r.get("status"),
            "statusLabel": PATH_STATUS_LABELS.get(r.get("status"), "未知"),
        })
    return _wrap(summary, items, total=len(rows), note=note)


@registry.register(
    name="get_learning_path_detail",
    description="查询单条学习路径的任务明细：课程、阶段、任务状态、分数与整体进度。"
                "用于回答“我的/某人的培训到哪一步了、还有哪些课没完成”",
    parameters={
        "type": "object",
        "properties": {"instance_id": {"type": "integer", "description": "学习路径实例ID"}},
        "required": ["instance_id"],
    },
    permission=("path:list", "path:self"),
    owner="培育决策",
)
async def get_learning_path_detail(ctx: dict[str, Any], instance_id: int) -> Any:
    data = await _get(f"/api/v1/agent/tools/learning-paths/{instance_id}", None, ctx) or {}
    tasks = data.get("tasks") or []
    done = sum(1 for t in tasks if t.get("taskStatus") == 2)
    summary = {
        "instanceId": instance_id,
        "employeeName": data.get("employeeName"),
        "targetPositionName": data.get("targetPositionName"),
        "progress": data.get("progress"),
        "status": data.get("status"),
        "statusLabel": PATH_STATUS_LABELS.get(data.get("status"), "未知"),
        "stageCount": len({t.get("stageNo") for t in tasks if t.get("stageNo")}),
        "doneCount": done,
        "taskCount": len(tasks),
    }
    items = [
        {"id": t.get("id"), "stageNo": t.get("stageNo"), "seqNo": t.get("seqNo"),
         "courseName": t.get("courseName"), "difficulty": t.get("difficulty"),
         "durationHours": t.get("durationHours"), "taskStatus": t.get("taskStatus"),
         "taskStatusLabel": TASK_STATUS_LABELS.get(t.get("taskStatus"), "未知"),
         "score": t.get("score")}
        for t in tasks[:30]
    ]
    return _wrap(summary, items, total=len(tasks))


@registry.register(
    name="get_learning_path_effect",
    description="查询某条学习路径的历史培训效果记录（参与率、通过率、培训前后分数与提升值）。"
                "只读已有记录，不触发新的效果模拟；用户要求重新模拟时引导到智能培训页面操作",
    parameters={
        "type": "object",
        "properties": {"instance_id": {"type": "integer", "description": "学习路径实例ID"}},
        "required": ["instance_id"],
    },
    permission="path:list",
    owner="培育决策",
)
async def get_learning_path_effect(ctx: dict[str, Any], instance_id: int) -> Any:
    rows = await _get(f"/api/v1/agent/tools/learning-paths/{instance_id}/effects", None, ctx) or []
    improves = [_score(r.get("improveValue")) for r in rows if r.get("improveValue") is not None]
    summary = {
        "instanceId": instance_id,
        "recordCount": len(rows),
        "bestImprove": max(improves) if improves else None,
    }
    return _wrap(summary, rows[:10], total=len(rows))


@registry.register(
    name="get_talent_pool",
    description="查询人才池配置与测算结果（各部门/职级的现有人数、需求人数、缺口）。"
                "返回 summary（配置数、现有人数合计、需求合计、缺口合计、按部门缺口 byDept）、configs 与 items。"
                "问“哪个部门缺口最大/各部门缺口”直接读 summary.byDept，一次调用即可，不要逐部门重复调用。"
                "结果为空说明尚未测算，应提示用户到页面点击“重新测算”，禁止编造缺口",
    parameters={
        "type": "object",
        "properties": {
            "dept_id": {"type": "integer", "description": "部门ID，可为空"},
            "level": {"type": "string", "description": "岗位职级，如 P5 / M3，可为空"},
            "limit": {"type": "integer", "description": "结果条数 1-30，默认 20"},
        },
    },
    permission="talentpool:manage",
    owner="梯队风险",
)
async def get_talent_pool(ctx: dict[str, Any], dept_id: int | None = None,
                          level: str = "", limit: int = 20) -> Any:
    data = await _get("/api/v1/agent/tools/talent-pool", None, ctx) or {}
    configs = data.get("configs") or []
    results = data.get("results") or []
    if dept_id is not None:
        configs = [c for c in configs if c.get("deptId") == dept_id]
        results = [r for r in results if r.get("deptId") == dept_id]
    if level:
        configs = [c for c in configs if c.get("positionLevel") == level]
        results = [r for r in results if r.get("positionLevel") == level]
    dept_gap: dict[str, dict[str, int]] = {}
    for r in results:
        name = str(r.get("deptName") or "未归属部门")
        acc = dept_gap.setdefault(name, {"currentNum": 0, "demandNum": 0, "gapNum": 0})
        acc["currentNum"] += int(r.get("currentNum") or 0)
        acc["demandNum"] += int(r.get("demandNum") or 0)
        acc["gapNum"] += int(r.get("gapNum") or 0)
    dept_gap = dict(sorted(dept_gap.items(), key=lambda kv: kv[1]["gapNum"], reverse=True))
    summary = {
        "configCount": len(configs),
        "currentNum": sum(int(r.get("currentNum") or 0) for r in results),
        "demandNum": sum(int(r.get("demandNum") or 0) for r in results),
        "gapNum": sum(int(r.get("gapNum") or 0) for r in results),
        "byDept": dept_gap,
    }
    note = None if results else "暂无测算结果，需在页面点击“重新测算”后查看"
    return _wrap(summary, results[:max(1, min(limit, 30))], total=len(results),
                 configs=configs[:30], note=note)


@registry.register(
    name="list_courses",
    description="查询培训课程库，返回 summary（总数、分类、难度分布）与最多 15 条明细（含适用岗位、技能、时长、大纲摘要）。"
                "支持关键词与课程分类过滤。用于回答“有哪些课程/推荐某类课程”",
    parameters={
        "type": "object",
        "properties": {
            "keyword": {"type": "string", "description": "课程名称或技能关键词，可为空"},
            "category_id": {"type": "integer", "description": "课程分类ID，可为空"},
            "limit": {"type": "integer", "description": "明细条数 1-20，默认 15"},
        },
    },
    permission="course:list",
    owner="培育决策",
)
async def list_courses(ctx: dict[str, Any], keyword: str = "", category_id: int | None = None,
                       limit: int = 15) -> Any:
    rows = await _get("/api/v1/agent/tools/courses",
                      {"keyword": keyword or None, "categoryId": category_id}, ctx) or []
    difficulty_dist: dict[str, int] = {}
    for r in rows:
        key = str(r.get("difficulty") if r.get("difficulty") is not None else "未知")
        difficulty_dist[key] = difficulty_dist.get(key, 0) + 1
    summary = {
        "total": len(rows),
        "categories": sorted({str(r.get("categoryName")) for r in rows if r.get("categoryName")}),
        "difficultyDist": difficulty_dist,
    }
    items = []
    for r in rows[:max(1, min(limit, 20))]:
        items.append({
            "id": r.get("id"), "courseName": r.get("courseName"),
            "categoryName": r.get("categoryName"), "courseType": r.get("courseType"),
            "skillNames": r.get("skillNames"),
            "applicablePositionName": r.get("applicablePositionName"),
            "difficulty": r.get("difficulty"), "durationHours": r.get("durationHours"),
            "provider": r.get("provider"), "outline": _truncate(r.get("outline"), 150),
        })
    return _wrap(summary, items, total=len(rows))


@registry.register(
    name="list_promotion_plans",
    description="查询晋升计划列表（计划名称、目标岗位、候选人数、条件），返回 summary 与最多 20 条明细。"
                "回答“有哪些晋升计划/某岗位的晋升方案”先用本工具拿 plan_id。"
                "需要一次性了解各计划有多少人符合条件时传 with_qualified=true，本工具会汇总 qualifiedCount，"
                "避免再对每个计划逐个调用 get_promotion_candidates 统计",
    parameters={
        "type": "object",
        "properties": {
            "keyword": {"type": "string", "description": "计划名称或目标岗位关键词，可为空"},
            "with_qualified": {
                "type": "boolean",
                "description": "true 时额外汇总各计划的合格人数与平均分；问“哪个计划有合格候选人”时填",
            },
            "limit": {"type": "integer", "description": "明细条数 1-30，默认 20"},
        },
    },
    permission="promotion:filter",
    owner="培育决策",
)
async def list_promotion_plans(ctx: dict[str, Any], keyword: str = "",
                               with_qualified: bool = False, limit: int = 20) -> Any:
    rows = await _get("/api/v1/agent/tools/promotion-plans", None, ctx) or []
    if keyword:
        kw = keyword.strip().lower()
        rows = [r for r in rows
                if kw in str(r.get("planName") or "").lower()
                or kw in str(r.get("positionName") or "").lower()]
    items = []
    for r in rows[:max(1, min(limit, 30))]:
        items.append({
            "id": r.get("id"), "planName": r.get("planName"),
            "targetPositionId": r.get("targetPositionId"),
            "positionName": r.get("positionName"),
            "description": _truncate(r.get("description"), 150),
            "conditions": r.get("conditions"), "candidateCount": r.get("candidateCount"),
        })

    qualified_info: dict[int, dict[str, Any]] = {}
    if with_qualified and items:
        async def fetch(plan: dict[str, Any]) -> tuple[int, dict[str, Any]]:
            pid = int(plan.get("id"))
            try:
                cands = await _get(f"/api/v1/agent/tools/promotion-plans/{pid}/candidates",
                                   None, ctx) or []
            except Exception as e:  # noqa: BLE001
                logger.warning("qualified summary failed for plan %s: %s", pid, e)
                return pid, {"qualifiedCount": None, "error": _truncate(e, 80)}
            qualified = [c for c in cands if c.get("qualified") == 1]
            qualified.sort(key=lambda c: -_score(c.get("comprehensiveScore")))
            scores = [_score(c.get("comprehensiveScore")) for c in qualified
                      if c.get("comprehensiveScore") is not None]
            return pid, {
                "qualifiedCount": len(qualified),
                "avgQualifiedScore": round(sum(scores) / len(scores), 1) if scores else None,
                "topQualified": (qualified[0].get("name") if qualified else None),
            }

        fetched = await asyncio.gather(*(fetch(plan) for plan in items))
        qualified_info = dict(fetched)
        for item in items:
            item.update(qualified_info.get(int(item["id"]), {}))

    return _wrap({"total": len(rows),
                  "totalCandidates": sum(int(r.get("candidateCount") or 0) for r in rows),
                  "totalQualified": sum(v.get("qualifiedCount") or 0
                                        for v in qualified_info.values()) if with_qualified else None},
                 items, total=len(rows))


@registry.register(
    name="get_promotion_candidates",
    description="查询某晋升计划下的候选人及综合得分、绩效、潜力、技能匹配、年限、是否符合条件与未通过原因。"
                "返回 summary（总数、合格/不合格数、平均分）与最多 20 条按综合分降序的明细",
    parameters={
        "type": "object",
        "properties": {
            "plan_id": {"type": "integer", "description": "晋升计划ID"},
            "qualified_only": {"type": "boolean", "description": "true 只看符合条件的人"},
            "limit": {"type": "integer", "description": "明细条数 1-30，默认 20"},
        },
        "required": ["plan_id"],
    },
    permission="promotion:filter",
    owner="培育决策",
)
async def get_promotion_candidates(ctx: dict[str, Any], plan_id: int,
                                   qualified_only: bool = False, limit: int = 20) -> Any:
    rows = await _get(f"/api/v1/agent/tools/promotion-plans/{plan_id}/candidates", None, ctx) or []
    all_total = len(rows)
    qualified_total = sum(1 for r in rows if r.get("qualified") == 1)
    if qualified_only:
        rows = [r for r in rows if r.get("qualified") == 1]
    total = len(rows)
    rows.sort(key=lambda r: -_score(r.get("comprehensiveScore")))
    scores = [_score(r.get("comprehensiveScore")) for r in rows
              if r.get("comprehensiveScore") is not None]
    summary = {
        "planId": plan_id,
        "total": total,
        "allTotal": all_total,
        "qualified": qualified_total,
        "unqualified": all_total - qualified_total,
        "avgScore": round(sum(scores) / len(scores), 1) if scores else None,
        "qualifiedOnly": qualified_only,
    }
    items = []
    for r in rows[:max(1, min(limit, 30))]:
        items.append({
            "employeeId": r.get("employeeId"), "name": r.get("name"),
            "deptName": r.get("deptName"), "positionName": r.get("positionName"),
            "comprehensiveScore": r.get("comprehensiveScore"),
            "perfScore": r.get("perfScore"), "potentialScore": r.get("potentialScore"),
            "skillMatch": r.get("skillMatch"), "workYears": r.get("workYears"),
            "qualified": r.get("qualified"),
            "qualifiedLabel": "符合条件" if r.get("qualified") == 1 else "不符合条件",
            "failReasons": _truncate(r.get("failReasons"), 200),
        })
    return _wrap(summary, items, total=total)


@registry.register(
    name="compare_promotion_candidates",
    description="对 2~5 名候选人在同一目标岗位下做对比，返回综合分、绩效、潜力、技能匹配与是否合格。"
                "用于回答“比较张三和李四谁更适合某岗位”。必须先拿到员工ID；返回 summary 给出最高分人选",
    parameters={
        "type": "object",
        "properties": {
            "target_position_id": {"type": "integer", "description": "目标岗位ID"},
            "employee_ids": {
                "type": "array",
                "items": {"type": "integer"},
                "description": "参与对比的员工ID，2~5 个",
            },
        },
        "required": ["target_position_id", "employee_ids"],
    },
    permission="promotion:compare",
    owner="培育决策",
)
async def compare_promotion_candidates(ctx: dict[str, Any], target_position_id: int,
                                       employee_ids: list[int]) -> Any:
    ids = list(dict.fromkeys(int(i) for i in (employee_ids or [])))[:5]
    if not ids:
        raise RuntimeError("请提供 2~5 个员工ID用于对比")
    rows = await _get("/api/v1/agent/tools/promotion-compare",
                      {"targetPositionId": target_position_id, "employeeIds": ids}, ctx) or []
    rows.sort(key=lambda r: -_score(r.get("comprehensiveScore")))
    best = rows[0] if rows else {}
    summary = {
        "targetPositionId": target_position_id,
        "count": len(rows),
        "bestEmployee": best.get("name"),
        "bestScore": best.get("comprehensiveScore"),
    }
    items = []
    for r in rows:
        items.append({
            "employeeId": r.get("employeeId"), "name": r.get("name"),
            "deptName": r.get("deptName"), "positionName": r.get("positionName"),
            "comprehensiveScore": r.get("comprehensiveScore"),
            "perfScore": r.get("perfScore"), "potentialScore": r.get("potentialScore"),
            "skillMatch": r.get("skillMatch"), "workYears": r.get("workYears"),
            "qualified": r.get("qualified"),
            "qualifiedLabel": "符合条件" if r.get("qualified") == 1 else "不符合条件",
            "failReasons": _truncate(r.get("failReasons"), 200),
        })
    return _wrap(summary, items, total=len(items))


@registry.register(
    name="simulate_promotion",
    description="对单个员工晋升到目标岗位做模拟评估，返回适配分、岗位匹配度、风险描述与结论。"
                "这是模拟参考，不是正式晋升结论，回答时必须注明“模拟结果”",
    parameters={
        "type": "object",
        "properties": {
            "employee_id": {"type": "integer", "description": "员工ID"},
            "target_position_id": {"type": "integer", "description": "目标岗位ID"},
            "plan_id": {"type": "integer", "description": "晋升计划ID，可为空"},
        },
        "required": ["employee_id", "target_position_id"],
    },
    permission="promotion:simulate",
    owner="培育决策",
)
async def simulate_promotion(ctx: dict[str, Any], employee_id: int, target_position_id: int,
                             plan_id: int | None = None) -> Any:
    data = await _get("/api/v1/agent/tools/promotion-simulate",
                      {"employeeId": employee_id, "targetPositionId": target_position_id,
                       "planId": plan_id}, ctx) or {}
    return {
        "summary": {
            "employeeId": employee_id,
            "name": data.get("name"),
            "targetPositionId": target_position_id,
            "positionName": data.get("positionName"),
            "fitScore": data.get("fitScore"),
            "positionMatch": data.get("positionMatch"),
            "conclusion": data.get("conclusion"),
        },
        "detail": data,
        "note": "模拟结果，仅作评估参考，不是正式晋升结论",
    }
