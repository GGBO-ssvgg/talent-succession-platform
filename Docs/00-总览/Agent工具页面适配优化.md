# Agent 工具页面适配优化

> 状态：已实现
> 更新时间：2026-11-02
> 作用：记录侧边栏 8 个页面各自的业务场景、对应 Agent 工具优化点、调整内容与验证结果。
> 读者：开发者（维护 Agent 工具）、报告撰写者（分析平台 Agent 章节）。
> 依赖：`Agent架构.md`（全局机制）、`../04-分析平台/02-Agent接入.md`（SSE 与工具端点）、`权限设计.md`。

## 一、一句话定位与核心机制

一句话：**工具全局注册，页面只改变"优先查什么、怎么解释、越界怎么引导"**；页面不硬性屏蔽工具，保证用户在同一会话里跨页追问仍能得到答案。

| # | 机制 | 说明 |
|---|---|---|
| 1 | 页面上下文透传 | 前端 `AgentDrawer.vue` 取 `route.path` → `chatStream(..., page)` → 请求体 `context:{page}` |
| 2 | 路径归一化 | `main.py` 的 `normalize_page()` 去掉查询串/锚点/尾部斜杠，`/archive/skills/` 与 `/archive/skills` 视为同一页 |
| 3 | 页面提示注入 | `supervisor.build_system_prompt(page)` 在系统提示后追加 `PAGE_HINTS[page]`，只影响查询重点与解释口径 |
| 4 | 统一返回结构 | 列表类工具统一为 `{summary, total, items}`，分布/合计放进 `summary`，`items` 只作样例 |
| 5 | 汇总前置 | 部门分布、等级分布、各计划合格人数等在工具层一次算好，避免模型逐维度重复调用 |

```
页面切换（/home → /succession/churn）
        │ route.path
        ▼
AgentDrawer.send() → POST /agent/chat {message, context:{page}}
        │
        ▼
main.normalize_page → ctx["page"]
        │
        ▼
supervisor.stream_reply → build_system_prompt(page) → 优先工具 + 口径 + 越界处理
        │
        ▼
tools（20 个，按用户权限裁剪）→ summary/items → 模型只解释 summary 与样例
```

## 二、侧边栏页面与工具映射

> 侧边栏实际页面 8 个；旧路由 `/analytics` 已重定向到 `/home`，不作为独立页面。

| 页面 | 路由 | 核心场景 | 用户核心诉求 | 主用工具 |
|---|---|---|---|---|
| 总览 | `/home` | 看全局健康度与未来趋势 | 现在怎么样、未来会怎样 | `get_talent_metrics`、`get_talent_forecast` |
| 我的工作台 | `/my` | 员工本人看画像与学习进度 | 我的能力短板、我的培训到哪一步 | `get_employee_profile`、`list_learning_paths`、`get_learning_path_detail` |
| 员工档案 | `/archive` | 按条件筛人、看分布与排名 | 某部门/某条件下有多少人、谁最长/最高 | `search_employees`、`list_departments`、`list_positions` |
| 技能树 | `/archive/skills` | 浏览技能分类与核心技能 | 有哪些核心技能、谁掌握某技能 | `search_skills`（+`search_employees`） |
| 梯队规划 | `/succession` | 关键岗位风险与继任 | 哪些岗位缺接班人、某岗位谁能接 | `list_key_positions`、`get_succession_candidates` |
| 流失预警与人才池 | `/succession/churn` | 员工流失处置 + 人才池测算 | 预警集中在哪些部门、缺口多少 | `list_churn_warnings`、`get_talent_pool`、`get_talent_metrics` |
| 智能培训 | `/training` | 课程检索、路径与效果 | 有哪些课、某路径效果如何 | `list_courses`、`list_learning_paths`、`get_learning_path_effect` |
| 晋升决策 | `/promotion` | 计划、候选人、对比、模拟 | 谁合格、谁更合适、模拟结果 | `list_promotion_plans`、`get_promotion_candidates`、`compare_promotion_candidates`、`simulate_promotion`、`search_promotion_cases` |

## 三、逐页优化点与验证

### 3.1 总览 `/home`

**场景与诉求**：管理者进入系统先看快照（在职、梯队完整度、储备率、风险占比），再问"未来几个季度流失率怎么走"。

**优化前问题**：`get_talent_forecast` 只认后端真实指标码 `INFLOW/OUTFLOW`。用户问"流失率"，模型先按 `metric_code=churn_rate` 查，返回空后再用全量指标重查，**同一问题调用 2 次**，并且容易把年度数据说成季度。

**调整内容**：
- 新增 `METRIC_ALIASES`：`churn_rate / 流失率 / 流失 / turnover → OUTFLOW`，`入职率 / 流入 → INFLOW`；
- 指标名不可识别时不返回空结果，改为回退全量并在 `summary.metricMatched=false` 中说明，避免模型换参数重试；
- `summary` 增加 `latestByMetric`（各指标最新值与周期）、`periodType:"year"`、`forecastPointCount`、`note`；
- 页面提示明确"预测只有年度粒度，问季度必须说明"。

**验证结果**（admin）：
| 问题 | 工具链 | Agent 内部耗时 | 结论可用性 |
|---|---|---|---|
| 未来几个季度流失率趋势如何？ | `get_talent_forecast`（1 次） | 4.47s | 主动说明"接口只能给年度预测"，并给出 2027/2028 预测值 3.33%、区间 2.83%~3.83% |

优化前同一问题 2 次调用、8.31s；优化后 1 次调用、4.47s。

---

### 3.2 我的工作台 `/my`

**场景与诉求**：员工本人查看自己的画像、学习路径进度与待完成任务。

**优化前问题**：账号未绑定员工档案时（admin 就是这种情况），`list_learning_paths` 留空 `employee_id` 会返回**当前账号可见的全部路径**，模型把全量 9 条路径当成"我的进度"解释。

**调整内容**：
- `list_learning_paths` 增加 `summary.scope`（`self` / `all`）与 `note`；未绑定时明确写"返回的是可见范围内全部路径，不是本人路径"；
- 工具描述与 `/my` 页面提示同步要求：看到 `scope=all` 必须直接说"未绑定员工档案，无法识别本人"，禁止当成本人数据；
- 本人场景仍沿用 `ctx.employee_id` 注入，员工无需提供 ID。

**验证结果**：
| 账号 | 问题 | 工具链 | 耗时 | 结论 |
|---|---|---|---|---|
| admin（未绑定） | 我的学习路径进行到哪一步？ | `list_learning_paths`（1 次） | 3.84s | 正确回答"未绑定员工档案"，把 9 条路径仅作为可见范围说明，未冒充本人 |
| staff（employeeId=2） | 我的学习路径进行到哪一步？ | `list_learning_paths` → `get_learning_path_detail` | 5.18s | 正确给出本人 1 条路径：进度 30%、4 个任务完成 1 个、当前第 1 阶段第 2 门课 |

---

### 3.3 员工档案 `/archive`

**场景与诉求**：按部门、学历、工龄、绩效、潜力、技能等条件筛人，看总数、分布、排名，必要时出名单卡片。

**调整内容**：
- 页面提示固定"部门名称先 `list_departments` 映射 ID，再 `search_employees`"；
- 名单类问题继续走 `view=true`，明细由前端卡片加载，模型只拿 `total + aggregates + 前 3 条样例`；
- 技能持有类问题先 `search_skills` 拿技能 ID，再用 `search_employees(skill_id)`，禁止估算人数。

**验证结果**（admin）：
| 问题 | 工具链 | 耗时 | 结论 |
|---|---|---|---|
| 研发部本科学历以上有多少人？ | `list_departments(keyword=研发)` → `search_employees(dept_id=2, group_by=education)` → 补一次在职状态过滤 | 9.33s | 117 人（本科 77 + 硕士 39 + 博士 1），明确限定"在职"，与页面口径一致 |

> 说明：本次模型为确认"本科以上+在职"补查了一次，属合理二次查询；同参数不会重复执行（指纹去重）。

---

### 3.4 技能树 `/archive/skills`

**场景与诉求**：浏览技能分类、识别核心技能，再追问"谁会某技能"。

**调整内容**：
- `search_skills` 返回 `summary`（分类数、技能数、核心技能数）+ 扁平化技能列表（含分类名）；
- 描述中明确"本工具不提供持有人数"，问人数必须转 `search_employees`；
- 长描述裁剪到 80 字，避免 50 项技能撑爆上下文。

**验证结果**（admin）：
| 问题 | 工具链 | 耗时 | 结论 |
|---|---|---|---|
| 有哪些核心技能？ | `search_skills(core_only=true)`（1 次） | 3.40s | 7 项核心技能、覆盖 5 个方向，并主动说明"持有人数需另查员工" |

---

### 3.5 梯队规划 `/succession`

**场景与诉求**：找没有接班人的关键岗位、看岗位风险等级、查看某岗位继任排名与就绪度。

**调整内容**：
- `list_key_positions` 增加 `keyword / dept_id / risk_level / has_candidate` 过滤与 `summary`（总数、高风险数、无候选数、平均最高分）；
- `items` 补 `riskLabel`（低/中/高），长字段不返回；
- `get_succession_candidates` 增加 `summary`（IMMEDIATE / ONE_YEAR / TWO_YEAR 人数、最高分）与 `readinessLabel`，`reason` 裁剪 120 字；
- 页面提示区分"无候选"与"有人选但风险高"，并强调岗位维度不等于员工流失预警。

**验证结果**（admin）：
| 问题 | 工具链 | 耗时 | 结论 |
|---|---|---|---|
| 哪些关键岗位没有合格继任者？ | `list_key_positions(has_candidate=false)` → 再查高风险岗位 | 6.53s | 先给严格结论"完全无候选人仅 1 个（行政专员）"，再补充 7 个高风险岗位及最高分，口径写明"岗位维度" |

---

### 3.6 流失预警与人才池 `/succession/churn`

**场景与诉求**：看高危员工预警集中在哪些部门、待处理量；同时看人才池各部门缺口。

**优化前问题（最严重）**：`list_churn_warnings` 的 `summary` 只有等级分布，没有部门分布。模型为了回答"集中在哪些部门"，**逐部门修改 `dept_name` 调用了 13 次预警工具 + 2 次人才池工具**，耗时 26.51s，且容易把 12 个部门的枚举结果拼错。

**调整内容**：
- `list_churn_warnings.summary` 新增 `byDept`（按部门计数，降序）与 `highRiskByDept`（高危按部门，降序）；
- 描述写明"问部门分布直接读 summary，一次调用即可，禁止逐部门反复调用"；
- `dept_name` 参数说明改为"仅在用户明确指定某个部门时填"；
- `get_talent_pool.summary` 新增 `byDept`（每部门 currentNum / demandNum / gapNum，按缺口降序）；
- 页面提示同步约束"禁止逐部门改参数反复调用"，并保留员工/岗位口径区分。

**验证结果**：
| 账号 | 问题 | 工具链 | 耗时 | 结论 |
|---|---|---|---|---|
| admin | 高危流失预警集中在哪些部门？人才池缺口多少？ | `list_churn_warnings(level=3)` + `get_talent_pool`（共 2 次） | 5.67s | 57 条高危、待处理 52；研发 21 / 销售 10 / 客户成功 8；人才池缺口 137，前五部门完整列出 |
| manager（部门范围） | 高危流失预警集中在哪些部门？ | `list_churn_warnings(level=3)`（1 次） | 3.99s | 21 条，全部在本部门；正确体现数据范围，未越权看全公司 |

优化前 15 次调用 / 26.51s；优化后 2 次调用 / 5.67s，**调用次数下降 87%，耗时下降 79%**。

---

### 3.7 智能培训 `/training`

**场景与诉求**：按主题找课程、查看学习路径与历史培训效果；生成路径与效果模拟仍到页面操作。

**调整内容**：
- `list_courses` 返回 `summary`（总数、分类、难度分布）+ 最多 15 条明细，`outline` 裁剪 150 字；
- `get_learning_path_effect` 只读已有记录，返回 `summary`（记录数、最大提升值）；
- 页面提示允许"关键词未命中时用上位词再查一次并说明检索词"，避免死循环；明确不触发写操作。

**验证结果**（admin）：
| 问题 | 工具链 | 耗时 | 结论 |
|---|---|---|---|
| 有哪些领导力课程？ | `list_courses(领导力)` → `list_courses(管理)` | 5.89s | 先说明"领导力"命中 0，再用"管理"命中 6 门，列出最贴近的团队/目标管理课，检索过程透明 |

---

### 3.8 晋升决策 `/promotion`

**场景与诉求**：看晋升计划、各计划合格人数、候选人分数、前两名对比、单人模拟、历史案例。

**优化前问题**：`list_promotion_plans` 只返回候选人数，模型要知道"哪个计划有多少人合格"，只能对每个计划各调一次 `get_promotion_candidates`，**5 次调用 / 13.73s**；且 `get_promotion_candidates(qualified_only=true)` 的 `summary.qualified` 会因过滤而等于 total，统计口径自相矛盾。

**调整内容**：
- `list_promotion_plans` 新增 `with_qualified`；为 true 时并行拉取各计划候选人，汇总 `qualifiedCount / avgQualifiedScore / topQualified`，`summary.totalQualified` 给出合计；
- `get_promotion_candidates` 的 summary 改为先统计全量再过滤：`allTotal / qualified / unqualified` 不再随 `qualified_only` 变化，新增 `qualifiedOnly` 标记；
- `compare_promotion_candidates` 返回 `bestEmployee / bestScore`，长 `failReasons` 裁剪 200 字；
- 页面提示明确"统计合格人数用 `with_qualified=true`，只有要名单/分数时才按 `plan_id` 查候选人"。

**验证结果**（admin）：
| 问题 | 工具链 | 耗时 | 结论 |
|---|---|---|---|
| 有哪些晋升计划？列出合格候选人，并比较前两名 | `list_promotion_plans(with_qualified)` → `get_promotion_candidates(plan 1, qualified_only)` → `compare_promotion_candidates`（3 次） | 10.44s | 2 个计划；技术经理合格 3 人、研发总监 0 人；前两名许文 79.41 / 梁鹏 76.55，维度对比完整，注明"不是正式晋升结论" |

优化前 5 次调用 / 13.73s；优化后 3 次调用 / 10.44s。

## 四、工具总表（20 个）

| # | 工具 | 页面归属 | 权限码 | 后端端点 | 统一返回要点 |
|---|---|---|---|---|---|
| 1 | `search_employees` | 档案/总览 | `employee:list` 或 `employee:self` | `/agent/tools/employees` | `total + aggregates + ≤10 条`，`view=true` 出卡片描述符 |
| 2 | `get_employee_profile` | 我的/档案 | `employee:list` 或 `employee:self` | `/agent/tools/employees/{id}/profile` | 画像完整字段 |
| 3 | `list_key_positions` | 梯队 | `succession:list` | `/agent/tools/key-positions` | `summary`（总数/高风险/无候选/均分）+ `riskLabel` |
| 4 | `get_succession_candidates` | 梯队 | `succession:list` | `/agent/tools/key-positions/{id}/candidates` | `summary` 就绪度分布 + `readinessLabel` |
| 5 | `list_churn_warnings` | 流失 | `churn:list` | `/agent/tools/churn-warnings` | `summary`（等级/待处理/`byDept`/`highRiskByDept`） |
| 6 | `get_talent_metrics` | 总览 | `dashboard:view` | `/agent/tools/metrics` | 指标快照 + 部门对比 + 风险分布 |
| 7 | `search_promotion_cases` | 晋升 | `promotion:case` | `/agent/tools/promotion-cases` | `summary`（年度/结果分布）+ ≤10 条 |
| 8 | `get_talent_forecast` | 总览 | `forecast:view` | `/agent/tools/forecast` | `latestByMetric` + 年度预测点 + 别名映射 |
| 9 | `list_departments` | 档案/流失 | `employee:list` | `/agent/tools/departments` | 部门字典（id/name/parentId） |
| 10 | `list_positions` | 档案 | `position:list` | `/agent/tools/positions` | 岗位字典（id/name/level/isKey） |
| 11 | `search_skills` | 技能树 | `skill:list` | `/agent/tools/skills` | 分类数/技能数/核心数 + 扁平技能 |
| 12 | `list_learning_paths` | 我的/培训 | `path:list` 或 `path:self` | `/agent/tools/learning-paths` | `summary.scope`（self/all）+ 状态/平均进度 |
| 13 | `get_learning_path_detail` | 我的/培训 | `path:list` 或 `path:self` | `/agent/tools/learning-paths/{id}` | 阶段数/完成数/任务明细 |
| 14 | `get_learning_path_effect` | 培训 | `path:list` | `/agent/tools/learning-paths/{id}/effects` | 记录数 + 最大提升值 |
| 15 | `get_talent_pool` | 流失 | `talentpool:manage` | `/agent/tools/talent-pool` | `summary.byDept`（现有人数/需求/缺口） |
| 16 | `list_courses` | 培训 | `course:list` | `/agent/tools/courses` | 分类/难度分布 + ≤15 条 |
| 17 | `list_promotion_plans` | 晋升 | `promotion:filter` | `/agent/tools/promotion-plans` | `with_qualified=true` 汇总各计划合格人数 |
| 18 | `get_promotion_candidates` | 晋升 | `promotion:filter` | `/agent/tools/promotion-plans/{id}/candidates` | `allTotal/qualified/unqualified` 固定口径 |
| 19 | `compare_promotion_candidates` | 晋升 | `promotion:compare` | `/agent/tools/promotion-compare` | 2~5 人对比 + `bestEmployee/bestScore` |
| 20 | `simulate_promotion` | 晋升 | `promotion:simulate` | `/agent/tools/promotion-simulate` | 适配分/匹配度/结论 + "模拟结果"标注 |

## 五、跨页一致性与边界

1. **不做硬屏蔽**：页面提示只调整优先工具与解释口径；用户在 `/archive` 追问晋升时仍能调用晋升工具，避免"换个页面就答不了"。
2. **权限不随页面变化**：工具集合仍按 `/auth/me` 的真实权限码裁剪；页面上下文不参与鉴权。
3. **统计口径统一**：员工流失预警（员工维度）与关键岗位继任风险（岗位维度）在所有页面提示、工具描述中均写明；`list_churn_warnings` 与 `get_talent_metrics.riskDist` 不混用。
4. **结果可溯源**：`done.tools` 返回本次工具链；`thought.page` 返回识别到的页面路由，便于排查"页面提示是否生效"。
5. **只读边界**：所有工具只读；生成路径、重新测算、效果模拟、正式晋升一律引导到页面。

## 六、验证方案与结果

### 6.1 静态验证

| 项 | 方法 | 结果 |
|---|---|---|
| Python 语法与注册 | venv 执行 import `backend_tools` / `supervisor`，读取 `registry.names()` 与 `PAGE_HINTS` | 20 个工具、8 个页面键，全部注册成功 |
| JSON Schema 合法性 | 遍历 `registry.schemas()` 检查 `type/function.name/parameters` | 20/20 通过 |
| 权限码一致性 | 对照后端 `@SaCheckPermission` 与 `sys_permission.perm_code` | 全部命中 |
| 后端编译 | `.\mvnw.cmd -q -DskipTests compile` | BUILD SUCCESS |
| 前端构建 | `pnpm build`（vue-tsc + vite） | 通过 |

### 6.2 在线逐页验证

环境：临时后端 8081（新代码）+ 临时 Agent 8001（新代码，`BACKEND_BASE_URL=http://localhost:8081`），不改动用户原有 8080 / 8000 进程。
请求：`POST http://localhost:8001/agent/chat`，body `{sessionId, message, context:{page}}`，header `satoken`。

| 页面 | 账号 | 工具实际调用次数 | Agent 内部耗时 | 页面识别 | 结论可用性 |
|---|---|---|---|---|---|
| `/home` | admin | 1 | 4.47s | `/home` | 年度预测 + 区间 + 口径说明 |
| `/my` | admin | 1 | 3.84s | `/my` | 正确识别未绑定档案 |
| `/my` | staff | 2 | 5.18s | `/my` | 本人路径进度与任务明细 |
| `/archive` | admin | 3 | 9.33s | `/archive` | 117 人，限定在职 |
| `/archive/skills` | admin | 1 | 3.40s | `/archive/skills` | 7 项核心技能 |
| `/succession` | admin | 2 | 6.53s | `/succession` | 1 个无候选 + 7 个高风险 |
| `/succession/churn` | admin | 2 | 5.67s | `/succession/churn` | 部门分布 + 缺口 137 |
| `/succession/churn` | manager | 1 | 3.99s | `/succession/churn` | 仅本部门 21 条 |
| `/training` | admin | 2 | 5.89s | `/training` | 领导力 0 → 管理 6 门 |
| `/promotion` | admin | 3 | 10.44s | `/promotion` | 2 计划、合格 3/0、前两名对比 |

指标达标情况：

| 指标 | 标准 | 实测 |
|---|---|---|
| 调用准确率 | 每页命中对应工具，无跨页误用 | 10/10 用例命中预期工具 |
| 响应效率 | 单问 ≤ 15s，且无同工具参数轮询 | 最慢 10.44s；最大调用数 3 次 |
| 结果可用性 | 结论含数值、范围、口径，无编造 | 10/10 通过；未绑定/无数据场景均明确说明，未编造 |

> 临时服务仅用于验证，验证结束后已停止；用户原有 8080 / 8000 未受影响。

## 七、遗留与后续

| 项 | 说明 | 建议 |
|---|---|---|
| 页面提示与工具描述双写 | 口径约束同时写在 `PAGE_HINTS` 与工具 `description`，改口径要同步两处 | 后续可抽成常量或配置表 |
| `agents/registry.py` 角色工具名 | 角色声明的 `tools` 仍是设计期名称，`/health` 仅展示 | 已修复，`/health` 展示与实际注册一致 |
| 模型对"领导力"无命中 | 课程库本身无该命名课程，已用上位词回退 | 课程库补充标签或在页面侧做同义词 |
| 在线验证依赖真实 Key | 模型选不选对工具受提示词与模型能力影响 | 每次改工具描述后重跑本文档第六节用例 |
