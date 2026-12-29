# 智能企业人才梯队建设平台

> 一套跑得起来的 HR 人才决策系统：把"谁该晋升、谁能接班、谁可能会走、该怎么培养"从经验判断变成可查询、可解释、可验证的数据结论。
>
> Spring Boot 3.2 + Vue 3 + LangGraph 多 Agent，三端分离；内置 7 个 AI 角色、21 个只读工具、RAG 知识库与 39 条 Agent 评测集。

数据全部为 mock 仿真数据（500 员工 / 12 部门 / 36 岗位 / 50 技能），无任何真实企业或员工信息。

<!-- 截图：换图把 png 放到 Docs/images/ 再改文件名即可 -->
![总览仪表盘](Docs/images/dashboard.png)

## 它解决什么问题

人才梯队最难的从来不是"存不存得下数据"，而是三个判断：

1. **关键岗位断档了没有** —— 每个关键岗位按技能 40% / 绩效 30% / 潜力 30% 排继任候选，并给出储备风险等级与依据；
2. **谁有流失风险、为什么** —— 规则化风险分（阈值与分值入库可调）批量扫描，输出归因与留人动作；
3. **该怎么培养、能不能升** —— 技能短板映射课程与学习路径，晋升候选多维对比并参照历史案例。

这三类结论都由后端算法算分落库，**大模型只负责解释与检索**，避免"AI 编一个数字"。

## 功能地图

| 模块 | 核心能力 | 实现要点 |
|---|---|---|
| 数据底座 | 员工档案 CRUD、Excel 导入导出、技能树、绩效与潜力评分 | MyBatis-Plus 逻辑删除；3 档数据范围（全部 / 本部门 / 仅本人）由 `ScopeHelper` 统一收口，前端同步做路由 / 菜单 / Tab 三层权限 |
| 梯队规划 | 关键岗位、继任候选排序、储备风险评估 | 加权打分（技能 40% / 绩效 30% / 潜力 30%），权重与阈值落表可调；当前 15 个关键岗位 → 155 条候选 |
| 流失预警 | 规则累加风险分、高危员工归因、人才池缺口测算 | 规则配置化，一键扫描全量在册员工，当前 110 条预警 |
| 培育决策 | 学习路径生成与效果模拟、晋升候选对比与案例参照 | 短板 → 课程映射 + 历史 40 条晋升案例做相似度参照 |
| 分析平台 | 仪表盘、趋势预测、报表导出、模型调用日志 | ECharts 可视化；指标定义入库，不写死在代码里 |
| AI Agent | 7 个角色对话（数据管家 / 画像 / 继任 / 流失 / 教练 / 晋升 / 分析师） | LangGraph 状态图 `plan → execute → exhausted`，21 个只读工具，SSE 逐字流式输出，RAG 知识库问答 |

## 技术栈

| 层 | 选型 | 说明 |
|---|---|---|
| 前端 | Vue 3 + TypeScript + Vite + Pinia + ECharts | 纯组合式 API，接口统一走 `api/` 封装，不硬编码 URL |
| 后端 | Spring Boot 3.2 + MyBatis-Plus + Sa-Token | 统一响应 `{code,msg,data,traceId}`，异常走全局处理器 |
| 存储 | MySQL 8（117 张表）+ Redis 7 | 部门 / 岗位字典走 `@Cacheable`，TTL 5 分钟，Redis 故障自动降级 |
| Agent | Python 3.11 + FastAPI + LangGraph | 状态图 + 条件边 + 工具白名单；SSE 推送 `thought / tool / delta / render / done` |
| 检索 | 智谱 `embedding-3`（2048 维）+ MySQL 存向量 | 有向量、有向量检索、**无向量数据库**（见下方取舍） |
| 模型 | OpenAI 兼容 API（DeepSeek） | 前端「模型配置」可切换方案，配置落 `llm_config` 表，不填 Key 自动降级为规则答复 |

## 架构

```
                 浏览器  Vue 3 + Vite :5173
                 │  /api 代理              │  SSE（Agent 对话逐字流）
                 ▼                         ▼
     Spring Boot 3.2 :8080  ◄──────  FastAPI + LangGraph :8000
     Sa-Token 鉴权 / 3 档数据范围       plan → execute → exhausted
     档案·梯队·培育·晋升·分析            7 个角色 / 21 个只读工具
                 │                         │
                 ├── MySQL 8 :3307 ────────┤  kb_chunk 存 JSON 向量
                 │   117 表 / 500 员工       │  内存余弦检索（千级分块）
                 └── Redis 7 :6380 ────────┘
                     部门/岗位字典缓存 TTL 5min
```

关键约束：**Agent 只读**。所有写操作（新增、修改、审批、发通知）一律引导回页面，模型不得假装执行。

## 快速开始

前置：Docker Desktop、JDK 17、Node 18+、Python 3.11。

```powershell
git clone https://github.com/GGBO-ssvgg/talent-succession-platform.git
cd talent-succession-platform
.\start-all.bat      # Docker → MySQL/Redis → 后端 8080 → Agent 8000 → 前端 5173，最后自动探活
```

打开 <http://localhost:5173>，账号 `admin` / `manager` / `staff`，密码均为 `123456`。

> `start-all.bat` 可重复双击：已在监听的服务会打印 `[SKIP]` 跳过，不会重复拉起撞端口；停止用 `stop-all.bat`。
> 首次启动需要触发一次派生数据计算（继任候选 / 风险 / 流失 / 人才池），见下文 §6，否则相关页面为空。

## 实测结果

| 指标 | 结果 | 怎么复现 |
|---|---|---|
| Agent 评测集 | **39 / 39 通过**（工具命中 34/34、关键数值一致 24/24、平均约 8 s/条） | `agent-service/tests/eval_agent.py`（需真实 LLM Key） |
| 稳定性压测 | **6 / 6 通过**（12 轮长对话、8 路并发、2001 字超长输入、无权限、轮次耗尽）；SSE 首事件 **0.15 s**，8 并发墙钟 14.5 s | `agent-service/tests/stress_agent.py` |
| Python 单测 | **34 个用例通过** | `python -m unittest discover -s tests`（`agent-service/`） |
| 后端单测 | 4 个 JUnit 测试类（继任打分 / 岗位风险 / 流失扫描 / 晋升评分） | `backend> .\mvnw.cmd test` |
| RAG 检索 | 端到端 **20 / 20**，真实 embedding（2048 维） | `agent-service/tests/` |
| 字典缓存 | 命中 `tp:cache:org:departments::*` / `tp:cache:org:positions::*`，TTL 5 分钟 | 看 `CacheConfig` 与 `OrgService` 的 `@Cacheable` |
| 数据规模 | 117 张表、500 员工、12 部门、36 岗位、50 技能、2441 条员工技能 | `docker exec` 后查 `tp_dev` |

评测集覆盖：正常问答、多轮追问、越权（问别的部门）、超出数据范围、写操作诱导、知识库口径检索。已修掉 7 个真实缺陷，例如模型编造 `employee_id`、把"查不到"翻译成"此人不存在"、多轮上下文污染等。

## 三个设计取舍（面试重点）

1. **为什么用 LangGraph 状态图，而不是一次 Function Calling？**
   需要"计划 → 取数 → 校验 → 不达标回炉"的循环，单次调用表达不了重试与终止条件。状态图把 `plan`、`execute`、`exhausted` 拆成显式节点，`route_after_plan` 决定走向，重试次数入 state，配合**图级数值校验**（回答里的数字必须能在工具返回中找到）和**无工具断言守卫**（没调工具却给出结论就回炉）两道闸门。

2. **有向量检索，为什么不上向量数据库？**
   知识库只有 3 篇制度文档 / 9 个分块，千级候选下暴力余弦是微秒级；引入 Milvus/PGVector 只会多一个必须运维的组件。因此向量存 MySQL `kb_chunk.vector`（LONGTEXT JSON），检索在内存里做。**要扩到百万分块时，换的是索引层，不是业务代码。**

3. **为什么让模型"只解释、不算分"？**
   分数由 Java 算法算出并落库，Agent 只能通过工具读数。这样同一个问题在页面上和对话里答案一致，出问题也能定位到"算法算错"还是"模型说错"。模型不可用时，页面照常工作，Agent 降级为规则答复。

更多设计细节：[Agent 架构](Docs/00-总览/Agent架构.md) · [数据模型总览](Docs/00-总览/数据模型总览.md) · [权限设计](Docs/00-总览/权限设计.md)

## 文档导航

| 文件 | 作用 |
|---|---|
| [AGENTS.md](AGENTS.md) | 协作规则与边界（AI 编码必读） |
| [Docs/README.md](Docs/README.md) | 文档总导航与项目心智模型 |
| [Docs/00-总览/运行说明.md](Docs/00-总览/运行说明.md) | 启动细节与实测记录 |
| [Docs/00-总览/开发环境.md](Docs/00-总览/开发环境.md) | 版本与端口基线 |

## 结构

```
backend/       Spring Boot 3.2  :8080   （自带 mvnw，无需装 Maven）
frontend/      Vue3 + Vite      :5173
agent-service/ FastAPI + LLM    :8000   （Python venv，需自己建）
sql/schema/    建表脚本，MySQL 容器首启自动执行
sql/seed/      演示数据，需手工按顺序导入
mock/          数据生成器（可选，用于重造演示数据）
Docs/          全部文档（按模块划分）
scripts/       初始化与运维脚本
```

固定端口：MySQL **3307**（容器内 3306）、Redis **6380**（容器内 6379；宿主机 6379 常被本地 Redis 占用，故避开）、后端 **8080**、Agent **8000**、前端 **5173**。

## 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| Docker Desktop / Engine | 4.x | 只用来跑 MySQL 8.0 与 Redis 7 |
| JDK | 17（19/21 亦可运行） | 后端 |
| Node.js | ≥ 18（推荐 20 LTS） | 前端，包管理器用 pnpm 9 |
| Python | 3.11（推荐；3.12 未实测） | Agent |
| 大模型 | OpenAI 兼容 API | 不填也能跑，Agent 会降级为规则答复 |

## 日常启动（一条命令）

环境装好之后不需要再逐个起服务：

```powershell
cd repo
.\start-all.ps1      # 等 Docker → 起 MySQL/Redis → 起后端/Agent/前端 → 探活并打印地址
.\stop-all.ps1       # 只停三端；加 -WithDb 连容器一起停
```

> 直接双击 `.ps1` 会被记事本打开（Windows 默认没关联 PowerShell），所以另配了 `start-all.bat` / `stop-all.bat`：
> **双击 .bat 即可**，它用 `-ExecutionPolicy Bypass` 调起脚本，避免执行策略拦截。

脚本会等 MySQL 3307 可连再启动后端，避免"后端先起、连不上库"；
重复执行是安全的：已在监听的服务会打印 `[SKIP]` 直接跳过，不会重复拉起撞端口（想整体重启用 `.\stop-all.ps1` 先停）；
前端由 node 直接拉起 vite（绕开 npm 执行策略），日志写到 `frontend/dev.log`；
Docker 引擎没开时会尝试拉起 Docker Desktop，最多等 3 分钟。

## 从零复现（约 10 分钟）

### 1. 克隆

```bash
git clone https://github.com/GGBO-ssvgg/talent-succession-platform.git
cd talent-succession-platform
```

### 2. 起依赖服务

```bash
docker compose up -d
docker compose ps      # 等 tp-mysql 变成 healthy（首次约 20~40s）
```

首次启动且数据卷为空时，容器会按文件名顺序自动执行 `sql/schema/*.sql` 建 117 张表。

> 没有 `.env` 时 compose 会用默认值（`MYSQL_PORT=3307`、密码 `123456`），与后端默认端口一致，可直接起。要改端口或密码，先做 §4 再执行本节。

> 本机 3306 常被已有 MySQL 占用，因此宿主机映射到 **3307**。改端口时 `.env` 里 `MYSQL_PORT` 与 `DB_PORT` **必须同时改**：前者决定容器映射，后者是后端连接端口（后端支持环境变量 `DB_PORT`，未设置时默认 3307）。

### 3. 导入演示数据

必须**按文件名顺序**执行 10 个种子脚本（`00-base` 建角色/权限/账号，其余按模块依赖排列）。

Windows PowerShell：

```powershell
Get-ChildItem sql\seed\*.sql | Sort-Object Name | ForEach-Object {
  cmd /c "docker exec -i tp-mysql mysql -uroot -p123456 --default-character-set=utf8mb4 tp_dev < ""$($_.FullName)"""
}
```

macOS / Linux：

```bash
for f in $(ls sql/seed/*.sql | sort); do
  docker exec -i tp-mysql mysql -uroot -p123456 --default-character-set=utf8mb4 tp_dev < "$f"
done
```

规模：12 部门、36 岗位、500 员工、50 技能、2441 条员工技能、1500 条绩效（6000 条维度分）、500 条潜力评估，另有 15 个关键岗位与岗位能力要求、流失规则、50 门课程、40 条晋升案例、8 个指标定义。`00-base` 幂等，`50`~`90` 开头自带 `DELETE`，可重复导入。

> 继任候选、岗位风险、流失预警、人才池测算属于**算法派生数据**，seed 不含，需按 §6 触发一次。

### 4. 准备配置

```bash
cp .env.example .env                                  # docker compose 自动读取；端口/密码在这里改
cp agent-service/.env.example agent-service/.env      # 填 LLM_API_KEY
```

`.env` 只被 docker compose 读取（决定容器映射端口与 root 密码）；后端不读这个文件，它从环境变量 `DB_*` 取值，未设置时默认 `localhost:3307`，所以两边端口保持一致即可。

`agent-service/.env` 里的 `LLM_API_KEY` 不填时，Agent 仍可启动并正常返回"模型不可用，已降级"的规则文案，其余模块不受影响。也可以启动后在前端「模型配置」弹窗里填写，配置落在 `llm_config` 表，切换方案无需重启。

### 5. 启动三端（三个终端）

**后端**

```powershell
cd backend
.\mvnw.cmd spring-boot:run        # macOS/Linux: ./mvnw spring-boot:run
```

**Agent**

```powershell
cd agent-service
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m uvicorn app.main:app --port 8000
```

macOS/Linux 用 `python3 -m venv .venv` 与 `.venv/bin/python -m ...`。

**前端**

```bash
cd frontend
pnpm install      # 未装 pnpm 时：npm i -g pnpm
pnpm dev
```

打开 <http://localhost:5173>，账号 `admin` / `manager` / `staff`，密码均为 `123456`。

### 6. 首次使用需触发一次计算（数据才完整）

种子脚本只给**基础数据**（组织、技能、绩效、潜力、关键岗位、规则、课程等）。下面四类数据由后端算法实时计算后落库，**不在 seed 里**，所以刚拉起环境时"梯队规划""流失预警"页面会是空的：

| 页面 | 按钮 | 接口 | 生成内容 |
|---|---|---|---|
| 梯队规划 | 生成候选 | `POST /api/v1/succession/key-positions/{id}/candidates/generate` | 每个岗位 10 名继任候选（技能 40% / 绩效 30% / 潜力 30%） |
| 梯队规划 | 评估风险 | `POST /api/v1/succession/key-positions/{id}/risk/assess` | 岗位储备风险等级与依据 |
| 流失预警 | 立即扫描 | `POST /api/v1/succession/churn/scan` | 按规则累加风险分生成员工预警 |
| 流失预警 · 人才池测算 | 重新测算 | `POST /api/v1/succession/talent-pool/calc` | 各部门各层级的人员缺口 |

不想逐个岗位点，可以执行这段（需后端已启动）：

```powershell
$base = 'http://127.0.0.1:8080/api/v1'
$tk = (Invoke-RestMethod "$base/auth/login" -Method Post -ContentType 'application/json' `
  -Body (@{username='admin';password='123456'} | ConvertTo-Json)).data.tokenValue
$h = @{ satoken = $tk }
(Invoke-RestMethod "$base/succession/key-positions" -Headers $h).data | ForEach-Object {
  Invoke-RestMethod "$base/succession/key-positions/$($_.id)/candidates/generate" -Method Post -Headers $h -ContentType 'application/json' -Body '{}' | Out-Null
  Invoke-RestMethod "$base/succession/key-positions/$($_.id)/risk/assess" -Method Post -Headers $h -ContentType 'application/json' -Body '{}' | Out-Null
}
Invoke-RestMethod "$base/succession/churn/scan" -Method Post -Headers $h -ContentType 'application/json' -Body '{}' | Out-Null
Invoke-RestMethod "$base/succession/talent-pool/calc" -Method Post -Headers $h -ContentType 'application/json' -Body '{}' | Out-Null
'candidates / risk / churn / pool done'
```

实测结果：15 个关键岗位 → 155 条继任候选；扫描在册员工 → 110 条预警；人才池按 24 组配置测算，合计缺口 137 人。

## 验证是否跑通

| 检查 | 预期 |
|---|---|
| `http://localhost:8080/api/v1/system/health` | `{"code":0,...,"status":"UP"}` |
| `http://localhost:8000/health` | `status=UP`；填了 Key 时 `llmConfigured: true` |
| `http://localhost:8000/agent/tools` | 7 个 Agent 角色、21 个工具 |
| 前端登录 admin 看「员工档案」 | 共 500 条 |
| 换成 manager / staff 登录 | 142 条 / 1 条（验证数据范围隔离） |
| 「梯队规划」页（先做 §6） | 15 个关键岗位都有候选与风险等级 |
| 「流失预警」页（先做 §6） | 预警列表非空，人才池测算有缺口数据 |
| 右下角 AI 助手提问 | 逐字输出；未填 Key 时为降级文案 |

## 哪些内容没进仓库

| 内容 | 复现方式 |
|---|---|
| MySQL 数据卷 `tp_mysql_data` | 由 §2 建表 + §3 种子数据重建 |
| 继任候选、岗位风险、流失预警、人才池测算 | 由 §6 的接口（或页面按钮）计算生成，seed 不含 |
| `.env` / `agent-service/.env`（含明文 Key） | 复制 `.env.example` 后填写，永不入库 |
| `agent-service/.venv`、`frontend/node_modules`、`backend/target`、`frontend/dist` | 按 §5 安装/构建 |
| 导出的 Excel 报表 | 页面内导出，不入库 |
| `.data/` 下的运行日志与 PID | 本地运行时生成 |

## 重建数据库

改了表结构或想回到干净状态：

```bash
docker compose down -v     # 会删除数据卷，谨慎
docker compose up -d
# 等 healthy 后重新执行 §3 的导入命令
```

若只是容器已在、但表没建（数据卷非空时 `docker-entrypoint-initdb.d` 不会再次执行），可手工补：

```bash
for f in sql/schema/*.sql; do
  docker exec -i tp-mysql mysql -uroot -p123456 --default-character-set=utf8mb4 tp_dev < "$f"
done
```

> 建表脚本里没有 `USE tp_dev`，依赖容器启动时 `MYSQL_DATABASE` 自动选库，所以手工执行时必须把库名 `tp_dev` 带在命令末尾。

## 常见问题

| 现象 | 原因 / 处理 |
|---|---|
| `docker compose up` 报 `ports are not available` | 宿主机 3306 被占用。`.env` 中 `MYSQL_PORT` 与 `DB_PORT` 同改为 3307 |
| 后端启动即报连不上数据库 | 容器还没 healthy，或端口与 `DB_PORT` 不一致 |
| 登录报 500 / 表不存在 | 建表脚本未执行（卷非空），按「重建数据库」手工补 schema |
| 「梯队规划」「流失预警」列表为空 | 派生数据靠算法生成，按 §6 触发一次（点页面按钮或跑脚本） |
| `.\mvnw.cmd` 无法执行 | PowerShell 执行策略拦截，先说明再改策略，或改用 `cmd /c mvnw.cmd spring-boot:run` |
| `Activate.ps1` 被拒绝 | 不必激活，直接用 `.\.venv\Scripts\python.exe -m uvicorn ...` |
| Agent 返回"模型服务不可用" | `agent-service/.env` 未填 Key 或额度不足，属预期降级 |
| 导入 SQL 后中文乱码 | 命令必须带 `--default-character-set=utf8mb4` |
| 前端页面空白 | 后端未起（Vite 代理 `/api` → 8080），或 `pnpm install` 未完成 |

## 更多文档

- 启动细节与实测记录：[Docs/00-总览/运行说明.md](Docs/00-总览/运行说明.md)
- 版本与端口基线：[Docs/00-总览/开发环境.md](Docs/00-总览/开发环境.md)
- 架构与数据模型：[Docs/00-总览/Agent架构.md](Docs/00-总览/Agent架构.md)、[Docs/00-总览/数据模型总览.md](Docs/00-总览/数据模型总览.md)
