-- =============================================================
-- S2 梯队演示数据：人才池 / 空缺模拟 / 流失评分卡 / 部门风险快照
-- 执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev < sql/seed/94-demo-succession-s2.sql
-- 说明：基于现有 16 个关键岗位 / 146 名继任候选 / 110 条预警派生，固定可复现
-- 幂等：有唯一键用 INSERT IGNORE，无唯一键按池/岗位整体守卫
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 1. 人才池定义 ----------
INSERT IGNORE INTO `talent_pool`
(`pool_code`,`pool_name`,`pool_type`,`description`,`criteria_desc`,`target_size`,`owner_id`,`status`) VALUES
  ('HIPO_2026','2026 高潜人才池','HIPO','面向潜力突出、可承担更大职责的员工','潜力评估 ≥85 分，按潜力分排序取前 40 人',40,1,1),
  ('KEYPOS_2026','2026 关键岗位人才池','KEY_POS','覆盖关键岗位现任与可迁移人才','关键岗位任职员工，按绩效与潜力综合排序取前 40 人',40,1,1),
  ('BACKUP_2026','2026 后备人才池','BACKUP','关键岗位继任候选的蓄水池','继任候选综合分排序取前 40 人，就绪度沿用候选结果',40,1,1);

-- ---------- 2. 池成员（每池 40 人，整体守卫避免重复追加） ----------
INSERT INTO `talent_pool_member`
(`pool_id`,`employee_id`,`dept_id`,`employee_name`,`source`,`match_score`,`potential_score`,
 `performance_score`,`readiness`,`in_reason`,`in_date`,`status`)
SELECT p.id, e.id, e.dept_id, e.name, 'RULE',
       ROUND(LEAST(100, pa.total_score), 2), ROUND(pa.total_score, 2),
       ROUND(COALESCE((SELECT r.score FROM performance_record r
                       WHERE r.employee_id = e.id AND r.deleted = 0
                       ORDER BY r.perf_year DESC, r.id DESC LIMIT 1), 60), 2),
       CASE WHEN pa.total_score >= 90 THEN 'IMMEDIATE'
            WHEN pa.total_score >= 80 THEN 'ONE_YEAR' ELSE 'TWO_YEAR' END,
       '高潜池自动入池：潜力评估前列', '2026-07-01', 1
FROM talent_pool p
JOIN employee e ON e.deleted = 0 AND e.status <> 3
JOIN potential_assessment pa ON pa.employee_id = e.id AND pa.deleted = 0 AND pa.assess_year = 2026
WHERE p.pool_code = 'HIPO_2026' AND p.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM talent_pool_member m WHERE m.pool_id = p.id)
ORDER BY pa.total_score DESC, e.id
LIMIT 40;

INSERT INTO `talent_pool_member`
(`pool_id`,`employee_id`,`dept_id`,`employee_name`,`source`,`match_score`,`potential_score`,
 `performance_score`,`readiness`,`in_reason`,`in_date`,`status`)
SELECT p.id, e.id, e.dept_id, e.name, 'RULE',
       ROUND(LEAST(100, 0.6 * pa.total_score
                   + 0.4 * COALESCE((SELECT r.score FROM performance_record r
                                     WHERE r.employee_id = e.id AND r.deleted = 0
                                     ORDER BY r.perf_year DESC, r.id DESC LIMIT 1), 60)), 2),
       ROUND(pa.total_score, 2),
       ROUND(COALESCE((SELECT r.score FROM performance_record r
                       WHERE r.employee_id = e.id AND r.deleted = 0
                       ORDER BY r.perf_year DESC, r.id DESC LIMIT 1), 60), 2),
       CASE WHEN COALESCE((SELECT r.score FROM performance_record r
                           WHERE r.employee_id = e.id AND r.deleted = 0
                           ORDER BY r.perf_year DESC, r.id DESC LIMIT 1), 60) >= 85 THEN 'IMMEDIATE'
            WHEN COALESCE((SELECT r.score FROM performance_record r
                           WHERE r.employee_id = e.id AND r.deleted = 0
                           ORDER BY r.perf_year DESC, r.id DESC LIMIT 1), 60) >= 75 THEN 'ONE_YEAR'
            ELSE 'TWO_YEAR' END,
       '关键岗池自动入池：关键岗位任职', '2026-07-01', 1
FROM talent_pool p
JOIN employee e ON e.deleted = 0 AND e.status <> 3
JOIN key_position kp ON kp.position_id = e.position_id AND kp.deleted = 0
JOIN potential_assessment pa ON pa.employee_id = e.id AND pa.deleted = 0 AND pa.assess_year = 2026
WHERE p.pool_code = 'KEYPOS_2026' AND p.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM talent_pool_member m WHERE m.pool_id = p.id)
ORDER BY pa.total_score DESC, e.id
LIMIT 40;

INSERT INTO `talent_pool_member`
(`pool_id`,`employee_id`,`dept_id`,`employee_name`,`source`,`match_score`,`potential_score`,
 `performance_score`,`readiness`,`in_reason`,`in_date`,`status`)
SELECT p.id, e.id, e.dept_id, e.name, 'RULE',
       ROUND(LEAST(100, sc.total_score), 2),
       ROUND(COALESCE(pa.total_score, sc.potential_score), 2),
       ROUND(COALESCE((SELECT r.score FROM performance_record r
                       WHERE r.employee_id = e.id AND r.deleted = 0
                       ORDER BY r.perf_year DESC, r.id DESC LIMIT 1), sc.perf_score, 60), 2),
       sc.readiness,
       '后备池自动入池：继任候选综合分前列', '2026-07-01', 1
FROM talent_pool p
JOIN succession_candidate sc ON sc.deleted = 0 AND sc.status = 1
JOIN employee e ON e.id = sc.candidate_id AND e.deleted = 0 AND e.status <> 3
LEFT JOIN potential_assessment pa ON pa.employee_id = e.id AND pa.deleted = 0 AND pa.assess_year = 2026
WHERE p.pool_code = 'BACKUP_2026' AND p.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM talent_pool_member m WHERE m.pool_id = p.id)
ORDER BY sc.total_score DESC, e.id
LIMIT 40;

UPDATE talent_pool p SET p.member_count = (
  SELECT COUNT(*) FROM talent_pool_member m WHERE m.pool_id = p.id AND m.status = 1 AND m.deleted = 0
) WHERE p.pool_code IN ('HIPO_2026','KEYPOS_2026','BACKUP_2026');

-- ---------- 3. 空缺模拟（每个关键岗位一条历史模拟） ----------
INSERT INTO `vacancy_simulation`
(`simulation_no`,`key_position_id`,`position_id`,`dept_id`,`position_name`,`critical_level`,
 `incumbent_id`,`incumbent_name`,`incumbent_risk`,`uniqueness_score`,`reserve_gap_score`,
 `impact_score`,`impact_level`,`scenario`,`simulate_date`,`affected_desc`)
SELECT CONCAT('VS2026', LPAD(x.kid, 4, '0')), x.kid, x.pid, x.did, x.pname, x.crit,
       x.incid, x.incname, x.risk, x.uniq, x.gap,
       ROUND(0.3 * x.crit_score + 0.25 * x.uniq + 0.25 * x.risk + 0.2 * x.gap, 2),
       1, 'IMMEDIATE', '2026-10-15',
       CONCAT('影响 ', x.dname, ' 的 ', x.pname, ' 岗位，需评估继任与外部补充')
FROM (
  SELECT kp.id kid, kp.position_id pid, kp.dept_id did, p.position_name pname, kp.critical_level crit,
         CASE kp.critical_level WHEN 3 THEN 100 WHEN 2 THEN 70 ELSE 40 END crit_score,
         (SELECT e.id FROM employee e WHERE e.position_id = kp.position_id
            AND e.deleted = 0 AND e.status <> 3 ORDER BY e.id LIMIT 1) incid,
         (SELECT e.name FROM employee e WHERE e.position_id = kp.position_id
            AND e.deleted = 0 AND e.status <> 3 ORDER BY e.id LIMIT 1) incname,
         COALESCE((SELECT MAX(w.risk_score) FROM churn_warning w
                   WHERE w.employee_id = (SELECT e.id FROM employee e
                     WHERE e.position_id = kp.position_id AND e.deleted = 0 AND e.status <> 3
                     ORDER BY e.id LIMIT 1) AND w.deleted = 0), 0) risk,
         (SELECT CASE WHEN COUNT(*) = 1 THEN 100 WHEN COUNT(*) = 2 THEN 70 ELSE 40 END
          FROM position p2 WHERE p2.position_name = p.position_name AND p2.deleted = 0) uniq,
         60 gap, d.dept_name dname
  FROM key_position kp
  JOIN position p ON p.id = kp.position_id AND p.deleted = 0
  JOIN department d ON d.id = kp.dept_id
  WHERE kp.deleted = 0
    AND NOT EXISTS (SELECT 1 FROM vacancy_simulation v WHERE v.key_position_id = kp.id)
) x;

UPDATE vacancy_simulation SET impact_level = CASE
    WHEN impact_score >= 75 THEN 3 WHEN impact_score >= 50 THEN 2 ELSE 1 END
WHERE deleted = 0;

UPDATE vacancy_simulation SET suggestion = CASE impact_level
    WHEN 3 THEN '立即启动继任沟通，同步启动外部寻访，并设置 30 天过渡方案'
    WHEN 2 THEN '优先内部继任，6 个月内完成培养与交接，外部渠道保持热备'
    ELSE '内部轮岗过渡即可，保留现有继任候选并年度复盘'
  END
WHERE deleted = 0;

-- ---------- 4. 流失评分卡因子（权重合计 100） ----------
INSERT IGNORE INTO `churn_model_factor`
(`factor_code`,`factor_name`,`factor_type`,`weight`,`calc_rule`,`enabled`,`description`,`sort_no`) VALUES
  ('TENURE','工龄段','RISK',20,'入职 1 年内 80 分、1~3 年 65 分、3~5 年 50 分、5~10 年 30 分、10 年以上 15 分',1,'新人融入与老员工稳定性双端口径',1),
  ('PERF_TREND','绩效趋势','RISK',20,'近两年绩效斜率下降越多分越高：50 - 斜率×10，夹取 0~100',1,'识别绩效持续下滑信号',2),
  ('POTENTIAL','潜力水平','RISK',15,'100 - 最近一次潜力评估总分',1,'潜力低且岗位要求高时流失风险上移',3),
  ('SKILL_BREADTH','技能广度','RISK',10,'100 - 技能数量×10，夹取 0~100',1,'技能单一导致岗位替代性低、外部机会吸引力高',4),
  ('WARNING_HISTORY','预警历史','RISK',20,'取最近一条流失预警的风险分',1,'规则引擎历史结论作为强先验',5),
  ('STAGNATION','晋升停滞','RISK',15,'当前岗位任职年限×15，夹取 0~100',1,'长期未轮岗/未晋升的倦怠信号',6);

-- ---------- 5. 部门月度风险快照（近 12 个月 × 12 部门） ----------
INSERT IGNORE INTO `churn_risk_snapshot`
(`dept_id`,`dept_name`,`period`,`employee_count`,`avg_risk`,`high_count`,`warning_count`,`churn_count`,`risk_index`)
SELECT d.id, d.dept_name,
       DATE_FORMAT(DATE_SUB('2026-11-01', INTERVAL (11 - n.n) MONTH), '%Y-%m'),
       (SELECT COUNT(*) FROM employee e WHERE e.dept_id = d.id AND e.deleted = 0 AND e.status <> 3),
       ROUND(38 + MOD(d.id * 7 + n.n * 3, 35), 2),
       MOD(d.id + n.n, 4),
       MOD(d.id * 2 + n.n, 9) + 1,
       MOD(d.id + n.n, 3),
       LEAST(100, ROUND(38 + MOD(d.id * 7 + n.n * 3, 35) * 0.6 + MOD(d.id + n.n, 4) * 6
                        + (MOD(d.id * 2 + n.n, 9) + 1) * 1.5, 2))
FROM department d
CROSS JOIN (
  SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
  UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
  UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11
) n
WHERE d.deleted = 0;
