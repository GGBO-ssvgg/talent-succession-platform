# Agent 架构

> 状态：已实现（工具 21 个、Agent 角色 7 个、LangGraph StateGraph 编排、RAG 知识库检索、页面上下文、工具调用审计、工具治理台账；前端逐字流式）　更新时间：2026-12-27
> 作用：给出 Agent 层的全局视图与约束；实现细节见 `04-分析平台/02-Agent接入.md`。
> 相关：`权限设计.md`、`接口规范.md`（第七节 SSE 协议）

## 一、分层

```
前端 AgentDrawer ──POST /agent/chat(satoken)──▶ Agent 服务(FastAPI:8000)
                                                  │ Supervisor：意图 → 工具 → 汇总
                                                  │ 工具：httpx 调后端，透传 satoken
                                                  ▼
                                            后端 /api/v1/agent/tools/**
```

**核心原则**：模型算分、Agent 解释与编排。LLM 不产出数字，只负责选工具和组织语言。

> 前端渲染：模型输出是标准 Markdown，`AgentDrawer.vue` 用 `markdown-it`（`html:false` + `breaks:true`）
> 渲染后经 `DOMPurify.sanitize` 再 `v-html`，双重防注入。用户消息仍走纯文本 `pre-wrap`。
> 抽屉宽度 600px——模型常输出表格与多级列表，420px 会挤成窄条。
>
> 交互参考飞书：助手消息不套气泡（左侧头像 + 纯文本排版），用户消息右侧浅蓝气泡；
> 工具调用折叠成一行灰条，点击展开工具名；逐字输出时正文末尾有闪烁光标；
> 输入框随内容增高，`Enter` 发送、`Shift+Enter` 换行，发送按钮内嵌在输入框右下角。

### 流式输出

后端用 OpenAI `stream:true`，`llm.chat_stream()` 把响应拆成两类事件往下游送：

| 事件 | 含义 | 前端处理 |
|---|---|---|
| `delta` + `append:true` | 正文的一个增量片段 | 追加到已有文本，形成打字机效果 |
| `delta` 无 `append` | 整段兜底（降级分支） | 直接覆盖 |

工具调用轮模型不吐正文（`tool_calls` 需要完整参数才能执行），此时前端只看到"正在分析…"，
拿到工具结果后的最后一轮才开始出现文字。实测单次问答产生 700~850 个 delta 事件，首字延迟 2~7s（含模型思考与工具调用）。

### 展示解耦（render 事件）

展示型问题（"列出…/看看名单/表格"）不走"工具把全部行灌进模型"的路子：

```
模型调 search_employees(view=true)
  → 后端返回 total + aggregates + view 描述符（不含全量明细）
  → Supervisor 发 render 事件，只把 total/aggregates 回灌模型
  → 前端按描述符参数直接调 /agent/tools/employees 分页取数，渲染表格卡片
```

约束：`view.type` 是白名单（当前仅 `employee_table`），模型不能自造组件；卡片取数仍用用户 satoken，
权限由后端 `ScopeHelper` 校验；模型上下文只有 total、聚合与**前 3 条样例**（用于点名），行数再多也不膨胀。
排名类问题（前 N 名/潜力最高/工龄最长）约定用 `sort_by + sort_order=desc + view=true`，回答只报前 3 名，完整名单交给卡片翻页。

> 踩坑：`AsyncOpenAI` 在切换 `base_url`/`api_key` 后必须重建客户端，否则连接被复用导致新配置不生效。
> `llm._get_client()` 按 `(base_url, api_key)` 做签名缓存自动重建。

> 前端三个坑（2026-10-20 修复，见 `AgentDrawer.vue`）：
> ① 消息对象必须是 `messages.value[i]` 返回的 reactive 代理；直接改 `push` 进去的原始对象不触发更新，表现为"等半天突然整段出现"。
> ② 每个分片全量跑 MarkdownIt + DOMPurify 会占满主线程，浏览器来不及绘制中间帧，需按 ~80ms 节流（`paintSoon`）。
> ③ 思考提示走独立字段 `thinking`，不能写进正文 `text`，否则会被 `append` 拼到回答开头。

### 会话持久化（历史记录）

会话不再只存在内存里，落`ai_agent_session` / `ai_agent_message`（原预留表，本次启用）：

```
前端 AgentDrawer
  ├─ GET    /api/v1/agent/sessions                    历史列表（按 user_id 隔离）
  ├─ GET    /api/v1/agent/sessions/{sid}/messages      切换会话时回填
  ├─ POST   /api/v1/agent/sessions/{sid}/rename       重命名
  └─ DELETE /api/v1/agent/sessions/{sid}               删除（连带消息）
                │
                ▼
Agent 服务 chat 入口
  ├─ GET  /api/v1/agent/sessions/internal/{sid}/history    取上下文（默认最近 10 条）
  └─ POST /api/v1/agent/sessions/internal/{sid}/messages  落库
                │  （转发用户 satoken，后端据此解析身份）
                ▼
      ai_agent_session / ai_agent_message
```

三条关键约定：

1. **身份隔离**：会话按 `user_id` 归属，改 `sessionId` 也读不到别人的对话。
2. **标题自动生成**：首条用户消息去空白后截断 60 字作为标题，不让用户手填。
3. **落库时机**：用户消息在请求开始时写，助手回答在流结束时**整体写一次**。
   > 踩坑：早期版本在每个 `delta` 分片都落库，一次回答产生 800+ 个事件，
   > 结果一条回答被存成上千行。会话表必须按"一轮一问答"两条记录写入。
4. **重启不丢**：Agent 服务无状态，重启后历史仍在，因为上下文每次都从后端读。

### 大模型方案配置（前端可配多套）

原先模型参数只能改 `.env` + 重启 Agent。现在提供可视化配置入口：

```
Agent 抽屉右上角 ⚙（需 system:manage）
        │
        ├── GET    /api/v1/system/llm/configs      列出方案（key 脱敏）
        ├── POST   /api/v1/system/llm/configs      新建（isActive=1 即启用）
        ├── PUT    /api/v1/system/llm/configs/{id} 编辑（key 留空=沿用原值）
        ├── POST   /api/v1/system/llm/configs/{id}/activate   切换生效方案
        ├── DELETE /api/v1/system/llm/configs/{id} 删除
        ├── POST   /api/v1/system/llm/test         测试连接（用表单值试，不落库）
        └── GET    /api/v1/system/llm/runtime      Agent 专用，拉生效方案明文
```

设计要点：

1. **改完立即生效**：Agent 在**每次对话前**调 `/llm/runtime` 同步一次，不需要重启任何服务。
2. **降级链**：数据库没有启用方案，或后端不可达 → 回退 `.env`，再不行才 `degraded=true` 规则模式。
3. **密钥不外泄**：列表与详情只返回 `sk-d****10fb` 形式；明文只在保存与测试连接时在服务端使用。
   `/llm/runtime` 会下发明文 Key 给 Agent，因此它**必须校验内部令牌**
   （请求头 `X-Internal-Token`，取值与 `INTERNAL_TOKEN` 一致）；该路径虽在 Sa-Token 白名单内，
   但没有令牌就会返回 `1403`，避免任何能访问 8080 端口的人直接拿到密钥。
4. **删除兜底**：删掉正在生效的方案时，自动启用最近更新的一条，避免 Agent 突然失联。
5. 表 `llm_config` 支持多方案并存，`is_active=1` 唯一。

### 密钥与入库安全

| 位置 | 存放形式 | 是否入库 |
|---|---|---|
| `agent-service/.env` | LLM Key 明文 | **否**（`.gitignore` 的 `*.env` 规则） |
| `agent-service/.env.example` | 占位符 `sk-your-key-here` | 是 |
| `llm_config.api_key` | 数据库明文列 | 表结构入库，**数据不入库** |
| `.data/`、日志、报表 | 运行时产物 | **否** |
| `*.sql.gz` / `dump.sql` | mysqldump 备份 | **否**（会导出 `llm_config` 明文 Key） |

> 提交前自检命令：
> ```bash
> git grep --cached -E "sk-[a-zA-Z0-9]{16,}"   # 应无输出
> git status --porcelain | grep -E "\.env$"    # 应无输出
> ```
> 另外：Key 一旦提交过就必须轮换，仅靠 `.gitignore` 无法清除历史记录。

## 二、角色

| 编号 | 角色 | 归属模块 | 状态 |
|---|---|---|---|
| A0 | Supervisor 编排 | 四 | 已实现（工具调用循环，最多 5 轮 + 重复调用去重） |
| A1 | 数据管家（录入/纠错） | 一 | 提示词已定义，写操作未开放 |
| A2 | 画像建模（技能/绩效/潜力解读） | 一 | 只读工具已接 |
| A3 | 继任规划 | 二 | 只读工具已接 |
| A4 | 流失预警 | 二 | 只读工具已接 |
| A5 | 学习路径 | 三 | 只读工具已接（生成路径未开放给 Agent） |
| A6 | 晋升评审 | 三 | 只读工具已接 |
| A7 | 分析报告 | 四 | 只读工具已接 |

> 当前所有 Agent 共用一套只读工具集，角色差异体现在提示词与工具推荐范围上；写操作一律不开放，避免 Agent 越权改数据。
>
> ⚠ 已知偏差（登记于待办）：`agents/registry.py` 中各角色声明的 `tools` 仍是设计期名称
> （如 `validate_employee_record`、`get_perf_trend`、`scan_churn_risk`），并未映射到实际注册的
> 21 个工具；`GET /health` 返回的角色 `tools` 仅供展示，Supervisor 实际按 §三的工具表 + 用户权限裁剪。

## 三、工具（21 个）

| 工具 | 后端接口 | 权限 | 行级数据范围 |
|---|---|---|---|
| `search_employees` | `/agent/tools/employees` | `employee:list` 或 `employee:self` | 本部门 / 仅本人 |
| `get_employee_profile` | `/agent/tools/employees/{id}/profile` | `employee:list` 或 `employee:self`（自助时省略 id 取本人） | 本部门 / 仅本人，越范围 1403 |
| `list_key_positions` | `/agent/tools/key-positions` | `succession:list` | 本部门 |
| `get_succession_candidates` | `/agent/tools/key-positions/{id}/candidates` | `succession:list` | 本部门，越范围 1403 |
| `list_churn_warnings` | `/agent/tools/churn-warnings` | `churn:list` | 本部门 |
| `get_talent_metrics` | `/agent/tools/metrics` | `dashboard:view` | 员工数 / 关键岗位 / 高危预警数均按部门 |
| `search_promotion_cases` | `/agent/tools/promotion-cases` | `promotion:case` | 跨部门参照（历史案例本来就要全公司看） |
| `get_talent_forecast` | `/agent/tools/forecast` | `forecast:view` | 全局或指定部门 |
| `list_departments` | `/agent/tools/departments` | `employee:list` | 当前账号可见部门 |
| `list_positions` | `/agent/tools/positions` | `position:list` | 当前账号可见岗位 |
| `search_skills` | `/agent/tools/skills` | `skill:list` | 全平台技能树（只读） |
| `list_learning_paths` | `/agent/tools/learning-paths` | `path:list` 或 `path:self` | 本人 / 本部门 |
| `get_learning_path_detail` | `/agent/tools/learning-paths/{id}` | `path:list` 或 `path:self` | 本人 / 本部门，越范围 1403 |
| `get_learning_path_effect` | `/agent/tools/learning-paths/{id}/effects` | `path:list` | 先校验路径归属再取效果 |
| `get_talent_pool` | `/agent/tools/talent-pool` | `talentpool:manage` | 本部门 |
| `list_courses` | `/agent/tools/courses` | `course:list` | 全平台课程（只读） |
| `list_promotion_plans` | `/agent/tools/promotion-plans` | `promotion:filter` | 当前账号可见计划 |
| `get_promotion_candidates` | `/agent/tools/promotion-plans/{id}/candidates` | `promotion:filter` | 计划内候选人 |
| `compare_promotion_candidates` | `/agent/tools/promotion-compare` | `promotion:compare` | 指定员工集合 |
| `simulate_promotion` | `/agent/tools/promotion-simulate` | `promotion:simulate` | 单员工模拟 |
| `kb_search` | Agent 内部：`/agent/kb/internal/chunks` 取块 + embedding 检索 | `kb:read` | 全平台制度文档（只读，无行级范围） |

约束：列表类工具统一返回 `{summary, total, items}`；分布、合计放在 `summary`，
`items` 只作样例并限制条数（岗位/候选/预警 20、课程 15、案例 10、预测 12），单条 JSON ≤4000 字符。
工具异常回灌给模型解释，不中断会话。
员工统计类问题（人数、工龄分布、部门分布）由后端聚合后返回 total 与 aggregates，模型不再拉取全量名单。
`search_employees` 参数按角度分组：
- 身份/组织：keyword / dept_name / dept_id / position_id / position_level / gender
  - `dept_name` 优先：工具层查部门字典精确/模糊匹配后转 `deptId`，未命中抛错并回灌可用部门清单（小模型会编造 `dept_id`，只靠提示词约束无效）
- 时间：tenure_min、tenure_max / age_min、age_max / hire_date_min、hire_date_max
- 资质/状态：education / status / include_inactive
  - `include_inactive` 默认 false，此时工具侧强制 `status=1`（在职口径）；用户明确要“含离职/全部”才传 true
- 绩效：perf_year / perf_min_score / perf_rating（S/A/B/C/D）
- 潜力：potential_min_score / potential_level（高潜/中潜/一般）
- 技能：skill_id / skill_min_level（1~5）/ certified_only
- 排序：sort_by（id、work_years、age、perf、potential）+ sort_order
- 聚合：group_by（dept、tenure、status、education、age）/ limit（≤10）

返回 `{total, groupBy, aggregates:[{key,count}], records:[精简明细：id/name/employeeNo/deptName/positionName/education/workYears/birthDate/age/hireDate/status/latestPerf/potential/skillCount]}`；
传 `view=true` 时额外返回 `view: {type:"employee_table", title, total, pageSize, params}`，`records` 只保留当前页 ≤50 条。
员工表字段在 SQL 层过滤；绩效、潜力、技能按**已授权的员工集合**在服务端补齐后过滤，不会跨权限查他人数据。

### 三之零、工具治理台账（S1-5，页面 `/agent/tools`）

Python registry 是运行时事实来源；数据库新增两张治理表，供页面查看、配置与审计：

| 表 | 作用 | 当前数据 |
|---|---|---|
| `agent_tool_def` | 工具台账：名称、描述、模块、归属模块、参数 Schema、所需权限、只读、超时、状态 | 21 条，与 registry 一一对应 |
| `agent_tool_permission` | 角色-工具矩阵（UK `role_id + tool_id`） | 47 条：ADMIN 21 / DEPT_MANAGER 21 / EMPLOYEE 5 |
| `ai_tool_call_log` | 运行时调用审计（Agent 回调写入） | 由每次工具调用累积 |

页面三个 Tab：工具台账（增改与 JSON Schema 校验）、角色权限矩阵（按模块分组勾选、整组保存）、调用审计（工具名/结果筛选、参数与结果摘要展开）。

> **一致性约束**：新增 Agent 工具必须同时改 `agent-service/app/tools/backend_tools.py`、`agent_tool_def` 与角色矩阵；
> 只改库不会让运行时多出工具，只改 Python 则页面台账缺记录。权限码必须与 `sys_permission.perm_code` 完全一致。

接口：`GET|POST /api/v1/agent/tools/defs`、`PUT /defs/{id}`、`GET|PUT /api/v1/agent/tools/permissions`、
`GET /api/v1/agent/audit`、`GET /api/v1/agent/audit/stats`（权限 `agent:tool:list / agent:tool:manage / agent:audit:view`）。

## 三之一、页面上下文（8 个页面）

工具全局注册，页面只改变"优先查什么、怎么解释、越界怎么引导"，不做硬屏蔽；同一会话跨页追问仍可正常回答。

```
route.path → AgentDrawer.send() → chatStream(..., page)
  → POST /agent/chat {context:{page}} → normalize_page
  → supervisor.build_system_prompt(page) = SYSTEM_PROMPT + PAGE_HINTS[page]
  → 工具集合仍按 /auth/me 权限裁剪（页面不参与鉴权）
```

| 页面 | 路由 | PAGE_HINTS 重点 |
|---|---|---|
| 总览 | `/home` | 快照用 metrics、趋势用 forecast；明确预测按年、只有 INFLOW/OUTFLOW |
| 我的工作台 | `/my` | 本人画像与路径；`scope=all` 时必须说明未绑定档案 |
| 员工档案 | `/archive` | 先部门字典再筛人；名单走 `view=true` |
| 技能树 | `/archive/skills` | 技能检索；人数必须另查员工，禁止估算 |
| 梯队规划 | `/succession` | 岗位风险与继任；区分"无候选"与"有候选但风险高" |
| 流失预警与人才池 | `/succession/churn` | 预警与人才池；部门分布读 `summary.byDept`，禁止逐部门重复调用 |
| 智能培训 | `/training` | 课程/路径/效果只读；关键词未命中允许一次上位词回退 |
| 晋升决策 | `/promotion` | 计划/候选人/对比/模拟；合格人数用 `with_qualified=true` 汇总 |

逐页优化点与实测结果见 `Agent工具页面适配优化.md`。

## 三之二、工具循环的两道保护

模型在真实数据上会"原地打转"（例如查不到人名就反复换参数重试），把轮次耗尽后被迫中断。因此编排层加了两道保护：

```
第 N 轮 LLM 返回 tool_calls
        │
        ├─ 指纹 = 工具名 + 排序后的参数 JSON
        │    ├─ 指纹已见过 → 不再请求后端，回灌"该查询已执行过"，轮次不消耗在重复调用上
        │    └─ 新指纹   → 执行工具，把结果作为 tool 消息回灌
        │
        └─ 本轮全部命中去重 → 追加一条 user 消息强制收敛："不要再调用工具，直接给结论或说未查到"
```

实测效果（mock 数据，admin 账号）：

| 问法 | 模型自主选择的工具链 |
|---|---|
| 查某员工画像 | `search_employees` → `get_employee_profile`（先查 ID 再取详情，两步链） |
| 研发部多少人 | `get_talent_metrics` → `search_employees(dept_name)` |
| 工龄大于 8 年的人有多少、按部门分布 | `search_employees(tenure_min=8, group_by=dept)`，只引用 total + aggregates |
| 高危流失预警 | `list_churn_warnings(level=3)` → `list_churn_warnings()` 兜底 |
| 某岗位继任候选 | `list_key_positions` → `get_succession_candidates(key_position_id)` |
| 问天气等无关问题 | 不调工具，直接说明能力边界 |

## 三之三、术语口径歧义与消解（踩坑记录）

平台里有两个都分 1/2/3 级但含义完全不同的指标，模型极易混淆并误报"口径不一致"：

| 名称 | 统计对象 | 来源字段 |
|---|---|---|
| **员工流失预警** | 员工个人 | `list_churn_warnings().warningLevel`、`metrics.highWarningCount` |
| **关键岗位继任风险** | 关键岗位 | `metrics.riskDist`、`metrics.highRiskRatio` |

消解做法（三处同时改，只改一处无效）：

1. `riskDist` 的 label 加限定词：`高危` → `岗位高危`，让返回值自我说明
2. `metrics` 增加 `highWarningCountScope` / `riskDistScope` 两个说明字段
3. 工具 `description` 与系统提示词各写一遍术语口径，要求模型回答时必须写明是"员工"还是"岗位"

修复前模型答"预警清单 0 条高危，但 riskDist 显示高危 8 人，建议核对口径"；
修复后答"当前无可用的 3 级员工流失预警，该统计针对员工个人，不是岗位风险"，并主动提示两者不要混用。

## 三之四、RAG 知识库检索（2026-12-27 落地）

解决"制度、口径类问题只能靠模型记忆"的问题：员工人数这类结构化数据走业务工具，
制度怎么规定走知识库原文检索，两者在提示词里显式分流（规则 18 / 19）。

```
上传文档(POST /system/kb/documents)
   → Python 按标题切分（max 400 字 / overlap 50，保留 heading）
   → 逐块 embedding（智谱 embedding-3，2048 维）
   → 回写 kb_chunk（vector 存 LONGTEXT JSON）
   → 内存余弦索引（TTL 60s 热更新，不引入 Milvus/pgvector）
   → kb_search(query) 返回 TopK 片段 + 来源 + 相似度
   → 模型只依据片段作答，句末标 [1][2]，未覆盖部分答"未查到"
```

职责划分（关键设计）：**Java 只负责存取与权限，切分与向量化全在 Python**。
`kb_document` / `kb_chunk` 存 MySQL；Agent 通过 `X-Internal-Token` 调
`/api/v1/system/kb/internal/*` 拉待向量化文档、回写块、标记失败，避免 Python 直连数据库。

| 设计点 | 做法 | 为什么 |
|---|---|---|
| 向量索引 | 纯 Python 暴力余弦，单例 + 双检锁 + TTL | 文档量级是几十篇几千块，暴力检索 <10ms；上向量库属过度设计 |
| 失败语义 | `EmbeddingUnavailable` → 工具抛"知识库检索暂不可用"；无命中 → 返回 `total=0` + "不要编造"提示 | 两者混同会让模型把"服务挂了"答成"制度里没规定" |
| 系统提示词 | 无命中必须答"知识库中未检索到"，**严禁常识补全** | 不写这句时，模型会用"绩效/能力/工龄"编造晋升分构成（实测复现并修复） |
| 相似度阈值 | `kb_min_score=0.25` 只作噪声地板 | 实测 embedding-3 对**无关**问题也给 0.55~0.59，正例 0.69~0.78，绝对阈值分不开，相关性判断只能交给提示词约束 |
| 触发词覆盖 | 工具描述与规则 18 都列出"构成 / 组成 / 包含哪些项 / 权重 / 比例 / 标准 / 学时 / 口径 / 流程" | 只写"制度怎么规定"时，模型对"晋升总分是怎么构成的"不检索而直接编造 |

接口：`POST /agent/kb/sync`（需 `kb:manage`，切分 + 向量化 + 回写）、`GET /agent/kb/status`（块数 / 维度 / 模型）。
前端页面：`平台管理 → 知识库`（`/system/kb`，Vue 页 `views/system/KnowledgeBase.vue`）—
文档列表与状态、新增原文、重新向量化、删除、分块预览抽屉、一键「同步向量化」；前端经 vite 代理 `/agent/kb` 直连 8000。
验证：真实 embedding-3 下 3 篇制度 → 9 块，端到端 20 项断言全过；评测集 10 条知识库用例全过（见 `AI评测报告.md`）。
页面闭环另验：新增《考勤管理办法》→ 状态 0 → 点同步 → `status=1`、3 块（heading 正确）→ 重新向量化 → 删除，全通过。

## 四、安全与降级

1. **身份透传**：Agent 不持有超级账号，工具用用户 token 调后端，功能权限与数据范围同前端
2. **工具按权限裁剪**：进入对话时先用 satoken 调 `/api/v1/auth/me` 取该用户真实权限码，
   只把**有权使用的工具**塞进本次 function calling 的 `tools` 列表。模型看不到无权限工具，
   因此不会反复撞权限墙。若一个工具都没有，直接回"当前账号没有可用的查询工具"。
   > 实测：staff（2 权限：`employee:self`、`path:self`）拿到 `search_employees`、`get_employee_profile`、
   > `list_learning_paths`、`get_learning_path_detail`、`kb_search`（前四个对 `self` 放行且只返回本人，知识库为全员可读）；
   > manager（21 权限）拿到对应模块工具；admin（91 权限）拿到全部 21 个。
   > 工具声明的权限码必须与后端 `sys_permission` 的 `perm_code`
   > 完全一致（用 `employee:list` 而非自定义的 `employee:read`），否则会全部被拒。
3. **只读**：涉及写操作一律回复"请到对应页面操作"
4. **可溯源**：`done` 事件返回本次调用的工具名；前端展示"已查询：…"
5. **审计落库**：每次工具调用（成功 / 权限拒绝 / 参数错误）由 `registry.call` 回调
   `POST /api/v1/agent/tools/call-log`，写入 `ai_tool_call_log`（`session_id / tool_name / args /
   result_summary / success / error_msg / cost_ms`）。`user_id / dept_id` 由后端按 token 解析，
   不接受 Agent 传入；上报失败只记日志，不中断对话。
6. **降级**：超时 30s、重试 1 次，仍失败返回规则化说明（`degraded=true`），页面功能不受影响

## 五、未实现（明确边界）

| 项 | 原因 | 计划 |
|---|---|---|
| 写操作 HITL 确认 | **V1 明确只读**：Agent 只回答问题与给出建议，写操作一律引导到页面，不返回 `need_confirm` | 若开放，先做确认卡片 + 审计 |
| `adopted` 人工采纳标记 | 字段已建，暂无"采纳"入口 | 前端加"采纳本结论"按钮后回写 |

## 五之一、编排实现：LangGraph StateGraph（2026-12-24 落地）

原先是 `supervisor.py` 里的手写 `while` 工具循环，现已改为 LangGraph 图，事件协议与前端零改动。

```
        ┌──────────────────────────────┐
        ▼                              │
START → plan ──有 tool_calls 且未超轮次──→ execute
          │                               │
          ├─ 无 tool_calls ─────────→ END  │
          └─ 超过轮次上限 ──→ exhausted ──→ END
```

| 文件 | 职责 |
|---|---|
| `app/graph/prompts.py` | SYSTEM_PROMPT、8 个页面提示、`MAX_ROUNDS=5`、`MAX_TOOL_CHARS=4000` |
| `app/graph/workflow.py` | `AgentState`（TypedDict）+ `plan/execute/exhausted` 三节点 + 条件边 `route_after_plan` |
| `app/graph/supervisor.py` | 兼容层，仅重导出，`main.py` 无需改动 |
| `tests/test_graph_workflow.py` | 7 个离线用例（打桩 LLM），覆盖工具轮、去重、轮次耗尽、render 解耦、工具报错、降级、无权限短路 |

两个实现细节：

1. **流式不被图阻塞**：节点把 SSE 事件推进 `asyncio.Queue`，图在后台任务里 `ainvoke`，外层边读队列边 `yield`，与改造前逐字输出体验一致。
2. **轮次语义**：`round` 记 plan 执行次数，允许 `MAX_ROUNDS` 次工具执行，之后仍给模型一次作答机会；若它继续要工具，走 `exhausted` 分支给出可操作提示（改造前是直接丢弃最后一次工具结果，现在不会）。

验证：`python -m unittest discover -s tests -t .` → 7 passed；`/agent/chat` 在无 Key 时按预期返回 `degraded=true` 规则文案。
