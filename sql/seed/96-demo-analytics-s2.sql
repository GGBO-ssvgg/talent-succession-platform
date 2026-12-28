-- =============================================================
-- S2 分析平台演示数据：看板组件/布局、报表订阅、操作审计
-- 执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev < sql/seed/96-demo-analytics-s2.sql
-- 幂等：唯一键用 INSERT IGNORE；日志类按整体守卫
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 1. 看板组件（5 个专题 × 3 个组件） ----------
INSERT IGNORE INTO `dashboard_widget`
(`widget_code`,`widget_name`,`board_code`,`widget_type`,`metric_code`,`config_json`,`sort_no`,`enabled`) VALUES
  ('capital_kpi_headcount','在职总人数','capital','KPI','headcount','{"unit":"人"}',1,1),
  ('capital_kpi_keycover','关键岗位覆盖','capital','KPI','key_coverage','{"unit":"%"}',2,1),
  ('capital_edu','学历结构','capital','PIE','education','{"dimension":"education"}',3,1),
  ('flow_kpi_inflow','年度入职','flow','KPI','inflow','{"unit":"人"}',1,1),
  ('flow_kpi_outflow','年度离职','flow','KPI','outflow','{"unit":"人"}',2,1),
  ('flow_trend','入离职趋势','flow','LINE','flow_trend','{"years":5}',3,1),
  ('succ_kpi_cover','梯队完整度','succession','KPI','team_integrity','{"unit":"%"}',1,1),
  ('succ_kpi_reserve','储备充足率','succession','KPI','reserve_adequacy','{"unit":"%"}',2,1),
  ('succ_readiness','就绪度结构','succession','BAR','readiness','{"dimension":"readiness"}',3,1),
  ('train_kpi_program','培训项目数','training','KPI','program_count','{"unit":"个"}',1,1),
  ('train_kpi_attend','平均出勤率','training','KPI','attendance_rate','{"unit":"%"}',2,1),
  ('train_roi','项目 ROI','training','BAR','roi','{"top":8}',3,1),
  ('promo_kpi_plan','晋升方案数','promotion','KPI','plan_count','{"unit":"个"}',1,1),
  ('promo_kpi_qualified','候选达标率','promotion','KPI','qualified_rate','{"unit":"%"}',2,1),
  ('promo_case','案例通过趋势','promotion','LINE','case_trend','{"years":5}',3,1);

-- ---------- 2. 看板布局 ----------
INSERT IGNORE INTO `dashboard_layout`
(`user_id`,`dept_id`,`board_code`,`layout_json`,`is_default`) VALUES
  (1,0,'capital','{"widgets":["capital_kpi_headcount","capital_kpi_keycover","capital_edu"]}',1),
  (1,0,'flow','{"widgets":["flow_kpi_inflow","flow_kpi_outflow","flow_trend"]}',1),
  (2,2,'succession','{"widgets":["succ_kpi_cover","succ_kpi_reserve","succ_readiness"]}',1),
  (2,2,'training','{"widgets":["train_kpi_program","train_kpi_attend","train_roi"]}',1);

-- ---------- 3. 报表订阅（2 个模板） ----------
INSERT INTO `report_schedule`
(`schedule_name`,`template_id`,`dept_id`,`cron_expr`,`recipients`,`file_format`,`enabled`,`last_run_time`,`next_run_time`,`creator_id`)
SELECT '人力资本月报', 1, NULL, '0 8 1 * *', 'admin@example.com,hr@example.com', 'EXCEL', 1,
       '2026-10-01 08:00:00', '2026-11-01 08:00:00', 1
WHERE NOT EXISTS (SELECT 1 FROM report_schedule s WHERE s.schedule_name = '人力资本月报');

INSERT INTO `report_schedule`
(`schedule_name`,`template_id`,`dept_id`,`cron_expr`,`recipients`,`file_format`,`enabled`,`last_run_time`,`next_run_time`,`creator_id`)
SELECT '研发中心梯队周报', 2, 2, '0 9 * * MON', 'manager@example.com', 'EXCEL', 1,
       '2026-10-26 09:00:00', '2026-11-02 09:00:00', 1
WHERE NOT EXISTS (SELECT 1 FROM report_schedule s WHERE s.schedule_name = '研发中心梯队周报');

-- ---------- 4. 操作审计（24 条示例，只增不改） ----------
INSERT INTO `sys_operation_log`
(`user_id`,`user_name`,`dept_id`,`module`,`operation`,`target_type`,`target_id`,`method`,`path`,`params`,`result`,`cost_ms`,`ip`,`create_time`)
SELECT x.uid, x.uname, x.did, x.module, x.op, x.target, x.tid, x.method, x.path,
       x.params, x.result, x.cost, '127.0.0.1',
       DATE_SUB('2026-11-01 18:00:00', INTERVAL x.seq HOUR)
FROM (
  SELECT 1 uid, '系统管理员' uname, 0 did, seq,
         ELT(1 + MOD(seq, 6), 'archive','succession','training','promotion','analytics','system') module,
         ELT(1 + MOD(seq, 4), 'CREATE','UPDATE','RUN','EXPORT') op,
         ELT(1 + MOD(seq, 5), '员工','继任计划','培训项目','晋升方案','报表') target,
         100 + seq tid,
         ELT(1 + MOD(seq, 3), 'POST','PUT','GET') method,
         CONCAT('/api/v1/demo/', seq) path,
         CONCAT('{"seq":', seq, '}') params,
         CASE WHEN MOD(seq, 9) = 0 THEN 'FAIL' ELSE 'OK' END result,
         30 + MOD(seq * 7, 260) cost
  FROM (
    SELECT 0 seq UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
    UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
    UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11
    UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
    UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19
    UNION ALL SELECT 20 UNION ALL SELECT 21 UNION ALL SELECT 22 UNION ALL SELECT 23
  ) n
) x
WHERE NOT EXISTS (SELECT 1 FROM sys_operation_log);
