# Agent 接入（分析平台 · 第二版）

> 状态：已实现（工具 21 个 / 身份透传 / SSE 逐字流式 / 页面上下文 / RAG 知识库 / 降级 / 工具调用审计）；真实模型 + 真实 embedding 已实测　更新时间：2026-12-27
> 作用：说明 Agent 如何取数、如何保证权限与可溯源。读者：开发者 + 报告撰写者。
> 相关：`../00-总览/权限设计.md`、`../00-总览/接口规范.md`

## 一、架构

```
浏览器（AgentDrawer）
   │ POST /agent/chat  + header satoken
   ▼
Agent 服务（FastAPI, 8000）
   │ Supervisor：意图 → 工具调用（最多 5 轮，重复调用指纹去重）→ 汇总
   │ 工具实现 httpx 调用后端，原样转发 satoken
   ▼
后端（Spring Boot, 8080）
   /api/v1/agent/tools/**  → 复用既有 Service 与权限注解
```

关键设计：**Agent 不持有超级账号**。它拿的是用户自己的 token，因此数据权限（3 档部门范围）与功能权限（`@SaCheckPermission`）与前端完全一致，不存在"通过 Agent 绕过权限"的通道。

## 二、工具清单（21 个）

| 工具 | 后端接口 | 权限 | 返回 |
|---|---|---|---|
| `search_employees` | `/agent/tools/employees` | `employee:list` 或 `employee:self` | total + 分组计数 + 最多 10 条精简明细；支持姓名/部门/岗位/职级/状态/性别/学历/工龄/年龄/入职日期/绩效/潜力/技能筛选与排序；`view=true` 时额外返回 `employee_table` 卡片描述符 |
| `get_employee_profile` | `/agent/tools/employees/{id}/profile` | `employee:list` 或 `employee:self`（自助时省略 id 取本人） | 基础信息 + 技能 + 最近绩效 + 潜力 |
| `list_key_positions` | `/agent/tools/key-positions` | `succession:list` | 关键岗位、候选数、最高分、风险 |
| `get_succession_candidates` | `/agent/tools/key-positions/{id}/candidates` | `succession:list` | 候选排名与缺口 |
| `list_churn_warnings` | `/agent/tools/churn-warnings` | `churn:list` | 预警清单 |
| `get_talent_metrics` | `/agent/tools/metrics` | `dashboard:view` | 健康度指标 + 部门对比 + 风险分布 |
| `search_promotion_cases` | `/agent/tools/promotion-cases` | `promotion:case` | 历史案例 + 年度/结果分布 |
| `get_talent_forecast` | `/agent/tools/forecast` | `forecast:view` | 年度预测点 + `latestByMetric`；指标别名自动映射 |
| `list_departments` | `/agent/tools/departments` | `employee:list` | 部门字典（名称→ID） |
| `list_positions` | `/agent/tools/positions` | `position:list` | 岗位字典（名称→ID/职级/是否关键） |
| `search_skills` | `/agent/tools/skills` | `skill:list` | 技能分类 + 技能（不提供持有人数） |
| `list_learning_paths` | `/agent/tools/learning-paths` | `path:list` 或 `path:self` | 路径列表 + `summary.scope`（self/all） |
| `get_learning_path_detail` | `/agent/tools/learning-paths/{id}` | `path:list` 或 `path:self` | 阶段、任务、分数、整体进度 |
| `get_learning_path_effect` | `/agent/tools/learning-paths/{id}/effects` | `path:list` | 历史效果记录（只读） |
| `get_talent_pool` | `/agent/tools/talent-pool` | `talentpool:manage` | 配置 + 测算结果 + `summary.byDept` 缺口 |
| `list_courses` | `/agent/tools/courses` | `course:list` | 课程库 + 分类/难度分布 |
| `list_promotion_plans` | `/agent/tools/promotion-plans` | `promotion:filter` | 计划列表；`with_qualified=true` 汇总合格人数 |
| `get_promotion_candidates` | `/agent/tools/promotion-plans/{id}/candidates` | `promotion:filter` | 候选人分数 + `allTotal/qualified/unqualified` |
| `compare_promotion_candidates` | `/agent/tools/promotion-compare` | `promotion:compare` | 2~5 人对比 + 最高分人选 |
| `simulate_promotion` | `/agent/tools/promotion-simulate` | `promotion:simulate` | 适配分/匹配度/结论（模拟口径） |
| `kb_search` | 内部 `/system/kb/internal/chunks` + 向量检索 | `kb:read` | 制度原文 TopK 片段 + 来源 + 相似度，无命中返回 `total=0` 与"不要编造"提示 |

工具返回值统一为 `{summary, total, items}`：分布与合计放 `summary`，`items` 只作样例并限制条数，
单条 JSON 超过 4000 字符截断，避免上下文爆炸。
员工统计类问题由 `search_employees` 在后端聚合，返回 `total` 与 `aggregates`，明细只作样例；
年龄/学历/入职/绩效/潜力/技能筛选与 `sort_by` 同样在服务端完成，模型只拿聚合与 ≤10 条明细。

**工具调用审计**：每次调用（成功 / 权限拒绝 / 参数错误）由 `registry.call` 回调
`POST /api/v1/agent/tools/call-log`，写 `ai_tool_call_log`。`user_id / dept_id` 后端按 token 解析，
不接受 Agent 传入；上报失败只记日志，不中断对话。

## 二之三、工具治理台账与角色矩阵（S1-5）

运行时工具仍由 `agent-service/app/tools/registry.py` 注册；数据库新增治理层，页面 `/agent/tools` 可查看与维护：

| 表 | 内容 | 初始数据 |
|---|---|---|
| `agent_tool_def` | 工具名、描述、模块、归属模块、参数 Schema、所需权限、只读、超时、状态 | 21 条 |
| `agent_tool_permission` | 角色-工具授权矩阵（UK `role_id + tool_id`） | 47 条：ADMIN 21 / DEPT_MANAGER 21 / EMPLOYEE 5 |
| `ai_tool_call_log` | 运行时调用审计，`registry.call` 回调写入 | 持续累积 |

页面能力：工具台账（新增/编辑，保存前校验 JSON Schema）、角色权限矩阵（按模块分组勾选、整组覆盖）、调用审计（按工具名/结果筛选，展开参数与结果摘要）。

| 方法 | 路径 | 权限 |
|---|---|---|
| GET / POST | `/api/v1/agent/tools/defs` | `agent:tool:list` / `agent:tool:manage` |
| PUT | `/api/v1/agent/tools/defs/{id}` | `agent:tool:manage` |
| GET / PUT | `/api/v1/agent/tools/permissions` | `agent:tool:list` / `agent:tool:manage` |
| GET | `/api/v1/agent/audit`、`/api/v1/agent/audit/stats` | `agent:audit:view` |

> 新增工具必须三处同步：`backend_tools.py` 注册、`agent_tool_def` 台账、`agent_tool_permission` 角色矩阵。
> 只改数据库不会让模型多出工具；只改 Python 则页面台账缺记录。权限码仍与 `sys_permission` 完全一致。

## 二之四、Agent 全屏工作台（S2）

新增 `/agent` 页面，把原先只存在于右下角抽屉的对话升级为全屏工作台：

| 能力 | 说明 |
|---|---|
| 历史会话 | 左侧列出本人会话，支持切换、删除、新建；数据来自 `ai_agent_session` |
| 全屏对话 | Markdown 渲染、流式增量、思考提示、工具标签、员工明细卡片 |
| 工具过程 | `tool` 事件收集工具名，`done` 事件补齐最终工具列表 |
| 页面上下文 | 发送时附带 `context.page=/agent`，Agent 选择通用工具与口径 |
| 会话回填 | 切换会话调用 `GET /agent/sessions/{id}/messages` |

**代理修正**：Vite 原先代理整个 `/agent` 到 8000，导致前端 `/agent` 与 `/agent/tools` 路由被 FastAPI 截获返回 404；S2 改为只代理 `/agent/chat`，其余 `/agent/*` 仍由前端路由处理。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v1/agent/sessions` | 历史会话 |
| GET | `/api/v1/agent/sessions/{sessionId}/messages` | 会话消息回填 |
| DELETE | `/api/v1/agent/sessions/{sessionId}` | 删除会话 |
| POST | `/agent/chat`（8000） | SSE 流式对话，Vite 仅代理该路径 |

## 二之二、页面上下文协议

前端 `AgentDrawer.vue` 发送时附带当前路由，Agent 据此选择优先工具与解释口径：

```json
POST /agent/chat
{
  "sessionId": "...",
  "message": "...",
  "context": { "page": "/succession/churn" }
}
```

链路：`route.path` → `context.page` → `main.normalize_page()`（去查询串/锚点/尾斜杠）
→ `ctx["page"]` → `supervisor.build_system_prompt(page)` 追加 `PAGE_HINTS`。

约定：

1. 页面只影响**提示词**（优先工具、统计口径、越界引导），**不参与鉴权、不硬屏蔽工具**；
2. `thought` 事件回传 `page`，便于排查页面提示是否生效；
3. 未命中页面路由时使用通用系统提示，不影响对话；
4. 8 个页面键：`/home`、`/my`、`/archive`、`/archive/skills`、`/succession`、`/succession/churn`、`/training`、`/promotion`。

逐页优化与验证见 `../00-总览/Agent工具页面适配优化.md`。

## 二之五、RAG 知识库检索（2026-12-27）

业务工具查的是**结构化数据**（多少人、谁的分数高），制度类问题（口径怎么定、标准是多少、流程怎么走）
查不到，此前只能靠模型记忆，会编造。补一条 RAG 链路：

```
上传 Markdown 原文 → 按标题切分(400 字 / overlap 50) → embedding-3 向量化(2048 维)
   → 回写 kb_chunk → 内存余弦索引(TTL 60s) → kb_search → 只依据片段作答并标 [1][2]
```

| 关注点 | 结论 |
|---|---|
| 向量库选型 | 不引入 Milvus/pgvector。文档量级是几十篇几千块，纯 Python 余弦暴力检索足够，少一个中间件 |
| 职责划分 | Java 只存取与鉴权；切分、向量化、检索全在 Agent 服务，通过 `X-Internal-Token` 内部接口协作 |
| 失败区分 | embedding 不可用 → 工具报"知识库检索暂不可用"；无命中 → `total=0` + "不要编造"，两者不能混 |
| 提示词分流 | 规则 18：制度/口径/构成/权重/比例/标准必须 `kb_search`；规则 19：多少人用业务工具，怎么规定用知识库 |
| 阈值 | `kb_min_score=0.25` 只作噪声地板。实测 embedding-3 对无关问题也给 0.55+，绝对阈值分不开，相关性判断交给提示词 |

踩坑：第一版工具描述只写"制度怎么规定"，问"晋升评审总分是怎么构成的"时模型**不检索、直接编造**
"绩效/能力/技能匹配/工作年限"。修法是把"构成/组成/包含哪些项/权重/比例"写进工具描述与提示词规则 18，
两个位置都写才稳定（只改一处仍会漏）。

前端入口：`平台管理 → 知识库`（`/system/kb`，`views/system/KnowledgeBase.vue`）。
列表含状态（待向量化 / 已就绪 / 失败 + 失败原因）、分块数、字数；支持新增原文、重新向量化、删除、
分块预览抽屉，以及一键「同步向量化」。前端通过 vite 代理 `/agent/kb` 直连 8000，不经过后端转发。

## 三、编排逻辑

```
system prompt（禁止编造数字、无数据就说"数据不足"；列表类工具优先读 summary）
  → 用户消息
  → 模型返回 tool_calls
      → 逐个执行，结果作为 tool 消息回灌（异常也回灌，让模型解释）
  → 最多 5 轮（同一工具+参数重复命中时不再请求后端，并强制收敛）
  → 输出结论（要求先结论后依据，并说明查询范围）
```

系统提示增加一条收敛规则：**同一工具禁止为了凑分布而逐个部门/逐个计划修改参数反复调用**，
分布与合计已由工具放在 `summary` 中（如 `byDept`、`byLevel`、`latestByMetric`、`qualifiedCount`）。

降级：模型超时/额度不足/无 Key 时，返回规则化说明，页面功能不受影响。

## 四、SSE 协议

| 事件 | data | 含义 |
|---|---|---|
| `thought` | `{agent, step, page}` | 开始处理；`page` 为识别到的页面路由 |
| `tool` | `{name, args, status}` | 工具调用中/完成 |
| `delta` | `{text, append?}` | 回答正文增量；`append:true` 追加，无 `append` 为整段兜底 |
| `render` | `{view:{type,title,total,pageSize,params}}` | 展示型卡片描述符；前端按参数自行分页取数，明细不进入模型上下文 |
| `done` | `{sessionId, degraded, model, tools, elapsed}` | 结束，带本次调用过的工具 |
| `error` | `{message}` | 异常 |

前端用 `fetch + ReadableStream` 解析（EventSource 不支持 POST）。

## 五、实测

### 5.1 基础能力

| 用例 | 结果 |
|---|---|
| Agent 服务启动 | `status UP`，`agents=7`，`tools=20` |
| 工具：指标 | 在职 458、梯队完整度 93.75%、储备充足率 25.00%、岗位风险占比 50.00% |
| 工具：员工检索 | total=500，返回 3 条 |
| 工具：员工画像 | 技能 2 项、潜力 63.89 |
| 权限穿透 | staff 调指标工具 → `1403 无权限访问该数据` |
| SSE 对话（已接 Key） | `degraded=false`，实测单次问答 700~850 个 delta 事件，工具链与结论正常 |
| SSE 对话（无 Key 降级） | 返回 `degraded=true` 的规则化提示，流式事件正常（保留兜底路径） |
| 前端构建 | 通过 |

### 5.2 页面上下文验证（2026-11-02）

测试方式：`POST /agent/chat` 携带 `context.page`，解析 SSE；仅统计带 `args` 的 `tool` 事件为一次真实调用。
admin 覆盖 8 页，另用 staff / manager 各补 1 页验证数据范围。

| 页面 | 验证问题 | 工具链（调用次数） | 耗时 | 结论 |
|---|---|---|---|---|
| `/home` | 未来趋势如何？ | `get_talent_forecast`（1） | 4.47s | 指标别名命中，按年返回，无需重试 |
| `/my` | 我的学习路径到哪一步？ | `list_learning_paths`（1） | 3.84s | 明确提示未绑定档案，不冒充本人数据 |
| `/archive` | 研发部本科以上有多少人？ | `list_departments`→`search_employees`（3） | 9.33s | 先查部门字典再筛人，total 可回溯 |
| `/archive/skills` | 有哪些核心技能？ | `search_skills`（1） | 3.40s | 不估算持有人数 |
| `/succession` | 哪些关键岗位缺继任？ | `list_key_positions`（2） | 6.53s | 区分“无候选”与“候选风险高” |
| `/succession/churn` | 高危预警集中在哪些部门？缺口多少？ | `list_churn_warnings`→`get_talent_pool`（2） | 5.67s | 部门分布读 `summary.byDept`，不再逐部门轮询 |
| `/training` | 有哪些领导力课程？ | `list_courses`（2） | 5.89s | 关键词未命中时上位词回退一次 |
| `/promotion` | 计划里谁合格？ | `list_promotion_plans`→`get_promotion_candidates`（3） | 10.44s | 用 `with_qualified` 汇总，口径一致 |

角色补充：

| 账号 | 页面 | 工具链（调用次数） | 耗时 | 结论 |
|---|---|---|---|---|
| staff | `/my` | `list_learning_paths`（2） | 5.18s | 仅本人路径（进度 30%、4 个任务完成 1 个） |
| manager | `/succession/churn` | `list_churn_warnings`（1） | 3.99s | 仅本部门 21 条，未越范围 |

关键前后对比：

| 页面 | 优化前 | 优化后 |
|---|---|---|
| `/succession/churn` | 15 次调用 / 26.51s（逐部门轮询 13 次 + 人才池 2 次） | 2 次 / 5.67s |
| `/promotion` | 5 次 / 13.73s（计划与候选人重复拉取） | 3 次 / 10.44s |
| `/home` | 2 次 / 8.31s（`churn_rate` 查空后重查全量） | 1 次 / 4.47s |

判定标准：工具命中正确、无跨页误用、数值可回溯、单轮 ≤15s，8 页均达标。逐页明细见
`../00-总览/Agent工具页面适配优化.md`。

## 六、启用真实模型

1. 复制 `agent-service/.env.example` 为 `.env`
2. 填 `LLM_API_KEY`（`LLM_BASE_URL`、`LLM_MODEL` 已预设为 DeepSeek）
3. 重启 Agent 服务，`/health` 中 `llmConfigured` 应为 `true`

> 2026-11-02 已填入 Key 并完成实测：`/health` 返回 `llmConfigured: true`，工具调用链、逐字流式与降级分支均验证通过。前端「模型配置」也可在 `llm_config` 中维护多套方案，改完即时生效（Agent 每次对话前拉 `/llm/runtime`）。

## 七、已知问题

| 问题 | 影响 | 计划 |
|---|---|---|
| ~~未接流式 token 输出~~ | 已解决：服务端 `stream=True` 逐块转发；前端早期版本因消息对象不是响应式代理、且每个分片都全量重渲染 Markdown，增量攒到最后才显示，现已修（rAF/定时器节流 + 取数组内代理对象） | — |
| ~~会话记忆仅进程内~~ | 已解决：会话与消息写 `ai_agent_session` / `ai_agent_message`，重启不丢；Redis 仅作将来缓存优化 | — |
| ~~工具调用日志未落库~~ | 已解决：`registry.call` 回调 `POST /api/v1/agent/tools/call-log` 写 `ai_tool_call_log`，含权限拒绝与参数错误事件；归属人由后端按 token 解析 | — |
| 无提示词注入专项测试 | 存在被诱导越权描述的风险 | 加一批对抗用例；工具白名单已限制影响面 |
| 未接 RAG | 课程/制度类问答只能查库 | 后续接 `ai_knowledge_doc` + 向量库 |
