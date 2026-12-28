-- =============================================================
-- S1-5 演示种子数据：Agent 工具定义 / 角色工具矩阵 / 指标血缘 / 指标快照 / 登录日志
-- 可重复执行：全部 INSERT IGNORE，不覆盖运行时产生的真实快照与日志
-- 执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev --default-character-set=utf8mb4 < sql/seed/91-demo-agent-metric.sql
-- =============================================================
SET NAMES utf8mb4;

-- -------------------------------------------------------------
-- 1. Agent 工具定义（与 agent-service/app/tools/backend_tools.py 一一对应）
-- -------------------------------------------------------------
INSERT IGNORE INTO `agent_tool_def`
(`tool_name`,`tool_desc`,`module`,`owner_batch`,`params_schema`,`required_perm`,`read_only`,`timeout_sec`,`status`) VALUES
('search_employees', '按姓名、部门、岗位、职级、在职状态、学历、工龄、年龄、绩效、潜力、技能等多条件筛选员工，返回命中总数、分组计数与精简明细', 'archive', '数据底座',
 '{"type":"object","properties":{"keyword":{"type":"string"},"dept_id":{"type":"integer"},"position_id":{"type":"integer"},"position_level":{"type":"string"},"status":{"type":"integer"},"gender":{"type":"integer"},"education":{"type":"string"},"tenure_min":{"type":"number"},"tenure_max":{"type":"number"},"age_min":{"type":"integer"},"age_max":{"type":"integer"},"hire_date_min":{"type":"string"},"hire_date_max":{"type":"string"},"perf_year":{"type":"integer"},"perf_min_score":{"type":"number"},"perf_rating":{"type":"string"},"potential_min_score":{"type":"number"},"potential_level":{"type":"string"},"skill_id":{"type":"integer"},"skill_min_level":{"type":"integer"},"certified_only":{"type":"boolean"},"sort_by":{"type":"string"},"sort_order":{"type":"string"},"group_by":{"type":"string"},"limit":{"type":"integer"},"view":{"type":"boolean"}}}',
 'employee:list,employee:self', 1, 10, 1),

('get_employee_profile', '查询单个员工的完整画像：基础信息、技能等级、最近年度绩效与最新潜力评估；员工自助时留空即查本人', 'archive', '数据底座',
 '{"type":"object","properties":{"employee_id":{"type":"integer"}}}',
 'employee:list,employee:self', 1, 10, 1),

('list_key_positions', '列出关键岗位及候选人数、最高候选分、风险等级，支持按岗位关键词、部门、风险等级、是否有候选过滤', 'succession', '梯队风险',
 '{"type":"object","properties":{"keyword":{"type":"string"},"dept_id":{"type":"integer"},"risk_level":{"type":"integer"},"has_candidate":{"type":"boolean"},"limit":{"type":"integer"}}}',
 'succession:list', 1, 10, 1),

('get_succession_candidates', '查询某关键岗位的继任候选排名，含匹配/绩效/潜力/总分、就绪度标签与缺口说明', 'succession', '梯队风险',
 '{"type":"object","properties":{"key_position_id":{"type":"integer"},"limit":{"type":"integer"}},"required":["key_position_id"]}',
 'succession:list', 1, 10, 1),

('list_churn_warnings', '查询员工流失预警清单，返回等级分布、待处理数与按部门分布，支持按等级、处理状态、部门名称过滤', 'succession', '梯队风险',
 '{"type":"object","properties":{"level":{"type":"integer"},"status":{"type":"integer"},"dept_name":{"type":"string"},"limit":{"type":"integer"}}}',
 'churn:list', 1, 10, 1),

('get_talent_metrics', '查询人才梯队健康度指标：在职人数、梯队完整度、储备充足率、风险占比、流失率、入职率与部门对比', 'analytics', '分析平台',
 '{"type":"object","properties":{}}',
 'dashboard:view', 1, 10, 1),

('search_promotion_cases', '检索历史晋升案例，支持按岗位、决策年度、决策结果与关键词过滤，返回年度与结果分布', 'promotion', '培育决策',
 '{"type":"object","properties":{"keyword":{"type":"string"},"target_position_id":{"type":"integer"},"decision_year":{"type":"integer"},"decision_result":{"type":"string"},"limit":{"type":"integer"}}}',
 'promotion:case', 1, 10, 1),

('get_talent_forecast', '查询人才指标趋势预测，指标为 INFLOW 流入人数与 OUTFLOW 流出人数，按年度统计，forecast=true 为预测值', 'analytics', '分析平台',
 '{"type":"object","properties":{"dept_id":{"type":"integer"},"metric_code":{"type":"string"},"limit":{"type":"integer"}}}',
 'forecast:view', 1, 10, 1),

('list_departments', '查询部门字典（id、名称、上级部门），用于把部门名称映射为 dept_id', 'archive', '数据底座',
 '{"type":"object","properties":{"keyword":{"type":"string"}}}',
 'employee:list', 1, 10, 1),

('list_positions', '查询岗位字典（id、岗位名称、职级、是否关键岗位），可按部门与关键词过滤', 'archive', '数据底座',
 '{"type":"object","properties":{"dept_id":{"type":"integer"},"keyword":{"type":"string"}}}',
 'position:list', 1, 10, 1),

('search_skills', '查询技能树（分类与技能），支持关键词、分类、是否核心过滤；技能持有人数需再调用 search_employees', 'archive', '数据底座',
 '{"type":"object","properties":{"keyword":{"type":"string"},"category_id":{"type":"integer"},"core_only":{"type":"boolean"},"limit":{"type":"integer"}}}',
 'skill:list', 1, 10, 1),

('list_learning_paths', '查询员工学习路径列表，返回进行中/已完成数、平均进度与明细；员工ID留空时按当前账号范围返回', 'training', '培育决策',
 '{"type":"object","properties":{"employee_id":{"type":"integer"},"status":{"type":"integer"},"limit":{"type":"integer"}}}',
 'path:list,path:self', 1, 10, 1),

('get_learning_path_detail', '查询单条学习路径的任务明细：课程、阶段、任务状态、分数与整体进度', 'training', '培育决策',
 '{"type":"object","properties":{"instance_id":{"type":"integer"}},"required":["instance_id"]}',
 'path:list,path:self', 1, 10, 1),

('get_learning_path_effect', '查询某条学习路径的历史培训效果记录：参与率、通过率、培训前后分数与提升值', 'training', '培育决策',
 '{"type":"object","properties":{"instance_id":{"type":"integer"}},"required":["instance_id"]}',
 'path:list', 1, 10, 1),

('get_talent_pool', '查询人才池配置与测算结果，返回各部门/职级现有人数、需求人数与缺口，可按部门、职级过滤', 'succession', '梯队风险',
 '{"type":"object","properties":{"dept_id":{"type":"integer"},"level":{"type":"string"},"limit":{"type":"integer"}}}',
 'talentpool:manage', 1, 10, 1),

('list_courses', '查询培训课程库，返回分类、难度分布与课程明细，支持关键词与分类过滤', 'training', '培育决策',
 '{"type":"object","properties":{"keyword":{"type":"string"},"category_id":{"type":"integer"},"limit":{"type":"integer"}}}',
 'course:list', 1, 10, 1),

('list_promotion_plans', '查询晋升计划列表（名称、目标岗位、候选人数、条件），可额外汇总各计划合格人数', 'promotion', '培育决策',
 '{"type":"object","properties":{"keyword":{"type":"string"},"with_qualified":{"type":"boolean"},"limit":{"type":"integer"}}}',
 'promotion:filter', 1, 10, 1),

('get_promotion_candidates', '查询某晋升计划下的候选人综合得分、绩效、潜力、技能匹配、年限与是否符合条件', 'promotion', '培育决策',
 '{"type":"object","properties":{"plan_id":{"type":"integer"},"qualified_only":{"type":"boolean"},"limit":{"type":"integer"}},"required":["plan_id"]}',
 'promotion:filter', 1, 10, 1),

('compare_promotion_candidates', '对 2~5 名候选人在同一目标岗位下做对比，返回综合分、绩效、潜力、技能匹配与合格判断', 'promotion', '培育决策',
 '{"type":"object","properties":{"target_position_id":{"type":"integer"},"employee_ids":{"type":"array","items":{"type":"integer"}}},"required":["target_position_id","employee_ids"]}',
 'promotion:compare', 1, 10, 1),

('simulate_promotion', '对单个员工晋升到目标岗位做模拟评估，返回适配分、岗位匹配度、风险描述与结论', 'promotion', '培育决策',
 '{"type":"object","properties":{"employee_id":{"type":"integer"},"target_position_id":{"type":"integer"},"plan_id":{"type":"integer"}},"required":["employee_id","target_position_id"]}',
 'promotion:simulate', 1, 10, 1),

('kb_search', '检索公司制度、流程、规范类文档原文（离职率口径、继任要求、晋升条件、培训规定、绩效规则等），返回片段、来源与相似度；只依据片段作答并标注引用编号', 'system', '分析平台',
 '{"type":"object","properties":{"query":{"type":"string"},"top_k":{"type":"integer"}},"required":["query"]}',
 'kb:read', 1, 30, 1);

-- -------------------------------------------------------------
-- 2. 角色-工具权限矩阵
--    管理员：全部；部门主管：全部业务工具；普通员工：仅自助类
-- -------------------------------------------------------------
INSERT IGNORE INTO `agent_tool_permission` (`role_id`,`tool_id`,`allowed`,`remark`)
SELECT 1, `id`, 1, '管理员全量授权' FROM `agent_tool_def`;

INSERT IGNORE INTO `agent_tool_permission` (`role_id`,`tool_id`,`allowed`,`remark`)
SELECT 2, `id`, 1, '部门主管业务查询' FROM `agent_tool_def`;

INSERT IGNORE INTO `agent_tool_permission` (`role_id`,`tool_id`,`allowed`,`remark`)
SELECT 3, `id`, 1, '员工自助查询'
FROM `agent_tool_def`
WHERE `tool_name` IN ('search_employees','get_employee_profile','list_learning_paths',
                      'get_learning_path_detail','kb_search');

-- -------------------------------------------------------------
-- 3. 指标血缘（8 个指标，每条 2 段）
-- -------------------------------------------------------------
INSERT IGNORE INTO `metric_lineage` (`metric_id`,`metric_code`,`seq_no`,`source_table`,`source_field`,`transform_desc`) VALUES
(1,'churn_rate',1,'employee','status','筛选 status=3 的离职人数作为分子'),
(1,'churn_rate',2,'employee','hire_date','按统计周期计算在职人数作为分母，结果×100'),
(2,'hire_rate',1,'employee','hire_date','近一年入职人数作为分子'),
(2,'hire_rate',2,'employee','status','在职人数作为分母，结果×100'),
(3,'team_integrity',1,'key_position','position_id','统计启用状态的关键岗位总数作为分母'),
(3,'team_integrity',2,'succession_candidate','key_position_id','存在候选人的关键岗位数作为分子，结果×100'),
(4,'reserve_adequacy',1,'key_position','position_id','统计启用状态的关键岗位总数作为分母'),
(4,'reserve_adequacy',2,'succession_candidate','readiness','IMMEDIATE / ONE_YEAR 候选达标的岗位数作为分子'),
(5,'high_risk_ratio',1,'key_position','position_id','统计启用状态的关键岗位总数作为分母'),
(5,'high_risk_ratio',2,'position_risk','risk_level','风险等级=3 的关键岗位数作为分子，结果×100'),
(6,'promotion_rate',1,'promotion_case','decision_result','当年 decision_result=PROMOTED 的数作为分子'),
(6,'promotion_rate',2,'employee','status','在职人数作为分母，结果×100'),
(7,'avg_perf',1,'performance_record','score','按 employee_id 取最新年度绩效分数'),
(7,'avg_perf',2,'performance_record','perf_year','按最新年度聚合求均值（口径 0~100）'),
(8,'avg_potential',1,'potential_assessment','total_score','按 employee_id 取最新一次潜力评估总分'),
(8,'avg_potential',2,'potential_assessment','assess_year','按最新年度聚合求均值（口径 0~100）');

-- -------------------------------------------------------------
-- 4. 指标快照历史（全公司口径 dept_id=0，近 3 个月）
--    运行时通过“生成快照”写入的记录优先级更高，这里用 INSERT IGNORE 不覆盖
-- -------------------------------------------------------------
INSERT IGNORE INTO `metric_snapshot`
(`metric_id`,`metric_code`,`dept_id`,`period`,`metric_value`,`calc_by`,`source_desc`) VALUES
(1,'churn_rate',0,'2026-08',8.60,NULL,'月度快照：员工状态统计'),
(1,'churn_rate',0,'2026-09',8.20,NULL,'月度快照：员工状态统计'),
(1,'churn_rate',0,'2026-10',7.90,NULL,'月度快照：员工状态统计'),
(2,'hire_rate',0,'2026-08',4.10,NULL,'月度快照：入职日期统计'),
(2,'hire_rate',0,'2026-09',3.80,NULL,'月度快照：入职日期统计'),
(2,'hire_rate',0,'2026-10',4.50,NULL,'月度快照：入职日期统计'),
(3,'team_integrity',0,'2026-08',62.00,NULL,'月度快照：关键岗位候选覆盖'),
(3,'team_integrity',0,'2026-09',63.50,NULL,'月度快照：关键岗位候选覆盖'),
(3,'team_integrity',0,'2026-10',65.00,NULL,'月度快照：关键岗位候选覆盖'),
(4,'reserve_adequacy',0,'2026-08',48.00,NULL,'月度快照：就绪度达标岗位'),
(4,'reserve_adequacy',0,'2026-09',50.00,NULL,'月度快照：就绪度达标岗位'),
(4,'reserve_adequacy',0,'2026-10',52.00,NULL,'月度快照：就绪度达标岗位'),
(5,'high_risk_ratio',0,'2026-08',18.50,NULL,'月度快照：高危岗位占比'),
(5,'high_risk_ratio',0,'2026-09',17.80,NULL,'月度快照：高危岗位占比'),
(5,'high_risk_ratio',0,'2026-10',16.90,NULL,'月度快照：高危岗位占比'),
(6,'promotion_rate',0,'2026-08',9.20,NULL,'月度快照：晋升案例统计'),
(6,'promotion_rate',0,'2026-09',9.20,NULL,'月度快照：晋升案例统计'),
(6,'promotion_rate',0,'2026-10',9.50,NULL,'月度快照：晋升案例统计'),
(7,'avg_perf',0,'2026-08',78.10,NULL,'月度快照：最新年度绩效均值'),
(7,'avg_perf',0,'2026-09',78.30,NULL,'月度快照：最新年度绩效均值'),
(8,'avg_potential',0,'2026-08',71.50,NULL,'月度快照：最新潜力均值'),
(8,'avg_potential',0,'2026-09',72.00,NULL,'月度快照：最新潜力均值'),
(8,'avg_potential',0,'2026-10',72.40,NULL,'月度快照：最新潜力均值');

-- -------------------------------------------------------------
-- 5. 登录日志示例（仅演示，真实登录会持续追加）
-- -------------------------------------------------------------
INSERT IGNORE INTO `sys_login_log` (`id`,`user_id`,`username`,`dept_id`,`ip`,`user_agent`,`success`,`fail_reason`,`login_time`) VALUES
(1,1,'admin',0,'127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126.0',1,NULL,'2026-10-29 09:12:33'),
(2,2,'manager',0,'127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126.0',1,NULL,'2026-10-30 08:45:10'),
(3,3,'staff',0,'127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Edge/126.0',1,NULL,'2026-10-30 17:20:05'),
(4,NULL,'admin',NULL,'127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126.0',0,'用户名或密码错误','2026-10-31 10:02:41'),
(5,1,'admin',0,'127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126.0',1,NULL,'2026-11-01 09:03:18'),
(6,2,'manager',0,'127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126.0',1,NULL,'2026-11-02 09:07:52');
