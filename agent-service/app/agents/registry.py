"""Agent 定义表。

一个 Agent = 身份提示词 + 可调用工具白名单 + 归属模块。
Supervisor 按意图路由到这里，不在这里写业务逻辑。

铁律：提示词必须要求"数值只能来自工具返回"，否则模型会编分数。
`tools` 里只能写 registry 中真实存在的工具名——`/agent/tools` 会做一次过滤并告警，
避免文档里出现"设计期名称"与真实工具两套说法。
"""

from dataclasses import dataclass, field


COMMON_RULES = """
通用规则（必须遵守）：
1. 任何人数、分数、比例、排名都必须来自工具返回结果，禁止推测或编造。
2. 工具没有返回需要的数据时，直接回答"数据不足，无法判断"，不要补全。
3. 结论要说明依据（调用了哪个工具、看了哪张表/哪条记录）。
4. 本平台 Agent 只读：涉及新增、修改、删除、审批、发通知等写操作时，
   回复"当前仅支持查询，请到对应页面操作"，不要假装已经执行。
5. 用中文回答，简洁，避免空话。
"""


@dataclass
class AgentDef:
    key: str
    title: str
    description: str
    system_prompt: str
    owner: str
    tools: list[str] = field(default_factory=list)


AGENTS: dict[str, AgentDef] = {
    "data_steward": AgentDef(
        key="data_steward",
        title="数据管家",
        description="员工档案检索、部门与岗位字典、技能口径确认",
        system_prompt="你是企业人才数据管家，负责把用户对员工档案的查询转成精确的检索条件，"
        "并指出缺失字段或口径歧义。"
        + COMMON_RULES,
        owner="数据底座",
        tools=[
            "search_employees",
            "get_employee_profile",
            "list_departments",
            "list_positions",
            "search_skills",
        ],
    ),
    "profiler": AgentDef(
        key="profiler",
        title="画像建模",
        description="员工画像、绩效与潜力解读",
        system_prompt="你是人才画像分析师，用数据和事实描述员工的能力结构与成长趋势，评分只能引用工具结果。"
        + COMMON_RULES,
        owner="数据底座/梯队风险",
        tools=["get_employee_profile", "search_employees"],
    ),
    "succession": AgentDef(
        key="succession",
        title="继任规划",
        description="关键岗位继任候选排序、储备缺口推演",
        system_prompt="你是继任规划顾问，负责评估关键岗位的接班人选与缺口，必须说明每位候选人与岗位要求的差距。"
        + COMMON_RULES,
        owner="梯队风险",
        tools=["list_key_positions", "get_succession_candidates", "get_talent_pool"],
    ),
    "retention": AgentDef(
        key="retention",
        title="流失预警",
        description="高危流失员工归因分析与留人建议",
        system_prompt="你是员工保留顾问，解释流失风险的主要驱动因素，并给出可执行的留人措施。"
        + COMMON_RULES,
        owner="梯队风险",
        tools=["list_churn_warnings", "get_talent_metrics"],
    ),
    "coach": AgentDef(
        key="coach",
        title="学习路径",
        description="技能短板诊断与学习路径解读",
        system_prompt="你是人才培养教练，先诊断能力短板，再结合课程库与既有学习路径给出培养建议。"
        + COMMON_RULES,
        owner="培育决策",
        tools=["search_skills", "list_courses", "list_learning_paths", "get_learning_path_detail"],
    ),
    "promotion": AgentDef(
        key="promotion",
        title="晋升评审",
        description="晋升候选人多维对比、历史案例参照与适配评估",
        system_prompt="你是晋升评审助手，多维对比候选人差异，引用相似历史案例，指出晋升后的潜在风险。"
        + COMMON_RULES,
        owner="培育决策",
        tools=[
            "get_promotion_candidates",
            "compare_promotion_candidates",
            "simulate_promotion",
            "search_promotion_cases",
        ],
    ),
    "analyst": AgentDef(
        key="analyst",
        title="分析报告",
        description="指标查询、趋势预测、制度口径检索与异常归因",
        system_prompt="你是人力资源数据分析师，先把问题转成可执行的指标查询，再解释结果；"
        "涉及制度口径时用 kb_search 查原文，不要凭记忆作答。"
        + COMMON_RULES,
        owner="分析平台",
        tools=["get_talent_metrics", "get_talent_forecast", "list_churn_warnings", "kb_search"],
    ),
}


def get_agent(key: str) -> AgentDef:
    return AGENTS[key]
