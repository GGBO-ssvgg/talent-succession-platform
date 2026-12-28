-- =============================================================
-- S2 一期演示数据：人才数据底座二期（绩效周期 / 目标 / 校准 / 盘点 / 导入 / 标签证书）
-- 执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev < sql/seed/93-demo-archive-s2.sql
-- 说明：全部基于现有 486 名在职员工派生，不新增真实个人数据，固定可复现
-- 幂等：有唯一键用 INSERT IGNORE，无唯一键用 NOT EXISTS 守卫
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 1. 绩效周期 ----------
INSERT IGNORE INTO `performance_cycle`
(`cycle_code`,`cycle_name`,`cycle_type`,`year`,`start_date`,`end_date`,`status`,`remark`) VALUES
  ('2025-YEAR','2025 年度绩效','YEAR',2025,'2025-01-01','2025-12-31',4,'已完成校准并关闭，用于跨年对比'),
  ('2026-YEAR','2026 年度绩效','YEAR',2026,'2026-01-01','2026-12-31',2,'当前周期，自评与上级评定进行中');

-- ---------- 2. 绩效目标（当前周期每人 3 条） ----------
INSERT IGNORE INTO `performance_goal`
(`cycle_id`,`employee_id`,`dept_id`,`goal_name`,`goal_type`,`weight`,`target_value`,`unit`,
 `self_score`,`leader_score`,`final_score`,`status`)
SELECT c.id, e.id, e.dept_id,
       '核心业务目标达成', 'KPI', 40, CONCAT('完成年度 KPI 的 ', 100 + MOD(e.id, 15), '%'), '百分制',
       LEAST(100, 76 + MOD(e.id, 20)), LEAST(100, 74 + MOD(e.id, 22)),
       LEAST(100, 74 + MOD(e.id, 22)), 3
FROM employee e
JOIN performance_cycle c ON c.cycle_code = '2026-YEAR' AND c.deleted = 0
WHERE e.deleted = 0 AND e.status <> 3;

INSERT IGNORE INTO `performance_goal`
(`cycle_id`,`employee_id`,`dept_id`,`goal_name`,`goal_type`,`weight`,`target_value`,`unit`,
 `self_score`,`leader_score`,`final_score`,`status`)
SELECT c.id, e.id, e.dept_id,
       '重点项目交付', 'OKR', 35, '按计划完成 2 个重点项目并验收', '项',
       LEAST(100, 72 + MOD(e.id, 24)), LEAST(100, 70 + MOD(e.id, 26)),
       LEAST(100, 70 + MOD(e.id, 26)), 3
FROM employee e
JOIN performance_cycle c ON c.cycle_code = '2026-YEAR' AND c.deleted = 0
WHERE e.deleted = 0 AND e.status <> 3;

INSERT IGNORE INTO `performance_goal`
(`cycle_id`,`employee_id`,`dept_id`,`goal_name`,`goal_type`,`weight`,`target_value`,`unit`,
 `self_score`,`leader_score`,`final_score`,`status`)
SELECT c.id, e.id, e.dept_id,
       '能力提升与团队协作', 'GS', 25, '完成年度学习计划并参与跨部门协作', '项',
       LEAST(100, 80 + MOD(e.id, 18)), LEAST(100, 78 + MOD(e.id, 20)),
       LEAST(100, 78 + MOD(e.id, 20)), 3
FROM employee e
JOIN performance_cycle c ON c.cycle_code = '2026-YEAR' AND c.deleted = 0
WHERE e.deleted = 0 AND e.status <> 3;

UPDATE performance_cycle c SET c.goal_count = (
  SELECT COUNT(*) FROM performance_goal g WHERE g.cycle_id = c.id AND g.deleted = 0
) WHERE c.cycle_code = '2026-YEAR';

-- ---------- 3. 绩效校准（研发中心 24 人，做小幅上调/下调） ----------
INSERT INTO `performance_calibration`
(`cycle_id`,`employee_id`,`employee_name`,`dept_id`,`before_score`,`after_score`,
 `before_rating`,`after_rating`,`adjust_reason`,`calibrator_id`,`calibrate_time`)
SELECT c.id, e.id, e.name, e.dept_id, r.score,
       LEAST(100, GREATEST(55, r.score - 2 + MOD(e.id, 5))),
       r.rating,
       CASE WHEN r.score >= 85 THEN 'A' WHEN r.score >= 75 THEN 'B+' ELSE 'B' END,
       '部门校准会：结合项目交付与团队贡献统一口径',
       1, '2026-06-20 10:00:00'
FROM performance_record r
JOIN employee e ON e.id = r.employee_id AND e.deleted = 0
JOIN performance_cycle c ON c.cycle_code = '2026-YEAR' AND c.deleted = 0
WHERE r.perf_year = 2026 AND r.perf_period = 'YEAR' AND r.deleted = 0
  AND e.dept_id = 2
  AND NOT EXISTS (SELECT 1 FROM performance_calibration pc WHERE pc.cycle_id = c.id)
ORDER BY r.score DESC
LIMIT 24;

-- ---------- 4. 人才盘点批次 ----------
INSERT IGNORE INTO `talent_review`
(`review_no`,`review_name`,`period`,`scope_desc`,`start_date`,`end_date`,`status`,`remark`) VALUES
  ('PD2025Y','2025 年度人才盘点','2025Y','全公司 12 个部门在职员工','2025-11-01','2025-12-15',3,'已归档，作为 2026 年盘点基线'),
  ('PD2026H1','2026 上半年人才盘点','2026H1','全公司 12 个部门在职员工','2026-06-01','2026-07-15',2,'已召开校准会，待归档');

-- ---------- 5. 盘点明细：2025 年度（绩效取 2025 年，潜力沿用最近一次评估） ----------
INSERT IGNORE INTO `talent_review_item`
(`review_id`,`employee_id`,`employee_no`,`employee_name`,`dept_id`,`position_name`,
 `performance_score`,`potential_score`,`performance_level`,`potential_level`,`grid_cell`,
 `action_suggestion`,`is_key_talent`,`remark`)
SELECT rv.id, e.id, e.employee_no, e.name, e.dept_id, p.position_name,
       ROUND(pr.score, 2), ROUND(pa.total_score, 2),
       CASE WHEN pr.score >= 80 THEN 'H' WHEN pr.score >= 60 THEN 'M' ELSE 'L' END,
       CASE WHEN pa.total_score >= 80 THEN 'H' WHEN pa.total_score >= 65 THEN 'M' ELSE 'L' END,
       CONCAT(CASE WHEN pa.total_score >= 80 THEN 'H' WHEN pa.total_score >= 65 THEN 'M' ELSE 'L' END,
              '-',
              CASE WHEN pr.score >= 80 THEN 'H' WHEN pr.score >= 60 THEN 'M' ELSE 'L' END),
       CASE
         WHEN pa.total_score >= 80 AND pr.score >= 80 THEN '超级明星：加速晋升与关键岗位历练'
         WHEN pa.total_score >= 80 AND pr.score >= 60 THEN '潜力新星：加速培养，轮岗历练'
         WHEN pa.total_score >= 80 THEN '潜力待释放：查找绩效阻碍，调整岗位'
         WHEN pa.total_score >= 65 AND pr.score >= 80 THEN '核心骨干：扩大职责并纳入继任池'
         WHEN pa.total_score >= 65 AND pr.score >= 60 THEN '中坚力量：稳步发展，专项能力提升'
         WHEN pa.total_score >= 65 THEN '待提升：制定个人改进计划'
         WHEN pr.score >= 80 THEN '待观察：绩效突出但潜力待验证，安排挑战任务'
         WHEN pr.score >= 60 THEN '绩效改进：绩效面谈 + 3 个月改进期'
         ELSE '需优化：重点辅导或岗位调整'
       END,
       CASE WHEN (pr.score >= 80 AND pa.total_score >= 65)
                 OR (pr.score >= 60 AND pa.total_score >= 80) THEN 1 ELSE 0 END,
       '2025 年度盘点基线'
FROM talent_review rv
JOIN employee e ON e.deleted = 0 AND e.status <> 3
JOIN performance_record pr ON pr.employee_id = e.id AND pr.deleted = 0
     AND pr.perf_year = 2025 AND pr.perf_period = 'YEAR'
JOIN potential_assessment pa ON pa.employee_id = e.id AND pa.deleted = 0
     AND pa.assess_year = 2026
JOIN position p ON p.id = e.position_id
WHERE rv.review_no = 'PD2025Y' AND rv.deleted = 0;

-- ---------- 6. 盘点明细：2026 上半年（绩效取 2026 年） ----------
INSERT IGNORE INTO `talent_review_item`
(`review_id`,`employee_id`,`employee_no`,`employee_name`,`dept_id`,`position_name`,
 `performance_score`,`potential_score`,`performance_level`,`potential_level`,`grid_cell`,
 `action_suggestion`,`is_key_talent`,`remark`)
SELECT rv.id, e.id, e.employee_no, e.name, e.dept_id, p.position_name,
       ROUND(pr.score, 2), ROUND(pa.total_score, 2),
       CASE WHEN pr.score >= 80 THEN 'H' WHEN pr.score >= 60 THEN 'M' ELSE 'L' END,
       CASE WHEN pa.total_score >= 80 THEN 'H' WHEN pa.total_score >= 65 THEN 'M' ELSE 'L' END,
       CONCAT(CASE WHEN pa.total_score >= 80 THEN 'H' WHEN pa.total_score >= 65 THEN 'M' ELSE 'L' END,
              '-',
              CASE WHEN pr.score >= 80 THEN 'H' WHEN pr.score >= 60 THEN 'M' ELSE 'L' END),
       CASE
         WHEN pa.total_score >= 80 AND pr.score >= 80 THEN '超级明星：加速晋升与关键岗位历练'
         WHEN pa.total_score >= 80 AND pr.score >= 60 THEN '潜力新星：加速培养，轮岗历练'
         WHEN pa.total_score >= 80 THEN '潜力待释放：查找绩效阻碍，调整岗位'
         WHEN pa.total_score >= 65 AND pr.score >= 80 THEN '核心骨干：扩大职责并纳入继任池'
         WHEN pa.total_score >= 65 AND pr.score >= 60 THEN '中坚力量：稳步发展，专项能力提升'
         WHEN pa.total_score >= 65 THEN '待提升：制定个人改进计划'
         WHEN pr.score >= 80 THEN '待观察：绩效突出但潜力待验证，安排挑战任务'
         WHEN pr.score >= 60 THEN '绩效改进：绩效面谈 + 3 个月改进期'
         ELSE '需优化：重点辅导或岗位调整'
       END,
       CASE WHEN (pr.score >= 80 AND pa.total_score >= 65)
                 OR (pr.score >= 60 AND pa.total_score >= 80) THEN 1 ELSE 0 END,
       '2026 上半年校准会结果'
FROM talent_review rv
JOIN employee e ON e.deleted = 0 AND e.status <> 3
JOIN performance_record pr ON pr.employee_id = e.id AND pr.deleted = 0
     AND pr.perf_year = 2026 AND pr.perf_period = 'YEAR'
JOIN potential_assessment pa ON pa.employee_id = e.id AND pa.deleted = 0
     AND pa.assess_year = 2026
JOIN position p ON p.id = e.position_id
WHERE rv.review_no = 'PD2026H1' AND rv.deleted = 0;

-- 补齐九宫格 L-L：校准会下调 4 名低潜员工的绩效（保留可追溯记录）
UPDATE talent_review_item i
SET i.performance_score = 56, i.performance_level = 'L', i.potential_level = 'L',
    i.grid_cell = 'L-L', i.action_suggestion = '需优化：重点辅导或岗位调整',
    i.remark = '校准会调整：绩效与潜力双低，进入改进计划'
WHERE i.id IN (
  SELECT t.id FROM (
    SELECT ti.id
    FROM talent_review_item ti
    JOIN talent_review rv2 ON rv2.id = ti.review_id AND rv2.review_no = 'PD2026H1'
    JOIN employee e2 ON e2.id = ti.employee_id
    WHERE e2.dept_id = 2 AND ti.deleted = 0
    ORDER BY ti.grid_cell = 'L-L' DESC, ti.potential_score ASC, ti.performance_score ASC
    LIMIT 4
  ) t
);

UPDATE talent_review rv SET rv.item_count = (
  SELECT COUNT(*) FROM talent_review_item i WHERE i.review_id = rv.id AND i.deleted = 0
) WHERE rv.review_no IN ('PD2025Y','PD2026H1');

-- ---------- 7. 员工外部工作经历 ----------
INSERT INTO `employee_work_history`
(`employee_id`,`dept_id`,`company_name`,`position_name`,`industry`,`start_date`,`end_date`,`achievement`)
SELECT e.id, e.dept_id,
       ELT(1 + MOD(e.id, 6), '杭州云启科技有限公司', '上海数联信息技术有限公司',
           '北京智谷软件有限公司', '深圳前海数据科技有限公司',
           '南京联创网络有限公司', '成都天府数字有限公司'),
       ELT(1 + MOD(e.id, 4), '软件开发工程师', '产品经理', '数据分析师', '项目实施顾问'),
       ELT(1 + MOD(e.id, 4), '互联网', '软件服务', '大数据', '企业服务'),
       DATE_SUB(e.hire_date, INTERVAL 4 YEAR), DATE_SUB(e.hire_date, INTERVAL 1 DAY),
       ELT(1 + MOD(e.id, 3), '独立负责核心模块交付', '主导跨团队项目落地', '获得年度优秀员工')
FROM employee e
WHERE e.deleted = 0 AND e.hire_date IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM employee_work_history h
                  WHERE h.employee_id = e.id AND h.company_name =
                        ELT(1 + MOD(e.id, 6), '杭州云启科技有限公司', '上海数联信息技术有限公司',
                            '北京智谷软件有限公司', '深圳前海数据科技有限公司',
                            '南京联创网络有限公司', '成都天府数字有限公司') AND h.deleted = 0);

-- ---------- 8. 员工证书 ----------
INSERT IGNORE INTO `employee_certificate`
(`employee_id`,`dept_id`,`cert_name`,`cert_type`,`cert_no`,`issue_org`,`issue_date`,`expire_date`,`level`,`status`,`remark`)
SELECT e.id, e.dept_id,
       ELT(1 + MOD(e.id, 5), 'PMP 项目管理专业人士', '信息系统项目管理师', '软件设计师',
           '人力资源管理师', '英语专业八级'),
       ELT(1 + MOD(e.id, 5), 'PRO', 'PRO', 'PRO', 'PRO', 'LANG'),
       CONCAT('CERT-', LPAD(e.id, 5, '0'), '-01'),
       ELT(1 + MOD(e.id, 5), 'PMI', '工信部', '工信部', '人社部', '教育部'),
       DATE_ADD(e.hire_date, INTERVAL 1 YEAR), '2029-12-31',
       ELT(1 + MOD(e.id, 3), '高级', '中级', '初级'), 1, '在职期间取得'
FROM employee e
WHERE e.deleted = 0 AND e.status <> 3 AND e.hire_date IS NOT NULL;

INSERT IGNORE INTO `employee_certificate`
(`employee_id`,`dept_id`,`cert_name`,`cert_type`,`cert_no`,`issue_org`,`issue_date`,`expire_date`,`level`,`status`,`remark`)
SELECT e.id, e.dept_id,
       ELT(1 + MOD(e.id, 3), '网络安全工程师', '数据库工程师', '云计算工程师'),
       'PRO', CONCAT('CERT-', LPAD(e.id, 5, '0'), '-02'), '工信部',
       '2019-06-30', '2023-06-30', '中级', 2, '已过期，需复训换证'
FROM employee e
WHERE e.deleted = 0 AND e.status <> 3 AND MOD(e.id, 3) = 0;

-- ---------- 9. 标签定义与员工标签 ----------
INSERT IGNORE INTO `tag_def` (`tag_code`,`tag_name`,`tag_type`,`color`,`description`,`status`) VALUES
  ('TECH_CORE','技术核心','SKILL','#2563EB','研发中心技术骨干','1'),
  ('HIGH_POTENTIAL','高潜力','ABILITY','#7C3AED','潜力评估 80 分以上','1'),
  ('KEY_TALENT','关键人才','ABILITY','#DC2626','九宫格核心区人才','1'),
  ('LEADERSHIP','管理后备','ABILITY','#EA580C','具备管理岗位胜任力','1'),
  ('CROSS_DEPT','跨部门协作','ABILITY','#0891B2','参与跨部门重点项目','1'),
  ('NEW_HIRE','新入职','STATUS','#16A34A','入职未满一年','1'),
  ('LONG_TENURE','长期服务','STATUS','#65A30D','司龄 10 年以上','1'),
  ('URGENT_GAP','紧缺技能','SKILL','#DB2777','当前岗位技能缺口较大','1'),
  ('MENTOR','内部导师','STATUS','#9333EA','已承担带教任务','1'),
  ('OVERSEAS','国际化','SKILL','#0EA5E9','具备海外项目或外语能力','1');

INSERT IGNORE INTO `employee_tag` (`employee_id`,`dept_id`,`tag_id`,`source`,`expire_date`,`remark`)
SELECT e.id, e.dept_id, (SELECT id FROM tag_def WHERE tag_code = 'HIGH_POTENTIAL'), 'RULE', NULL,
       '潜力评估自动打标'
FROM employee e
JOIN potential_assessment pa ON pa.employee_id = e.id AND pa.deleted = 0 AND pa.assess_year = 2026
WHERE e.deleted = 0 AND e.status <> 3 AND pa.total_score >= 80;

INSERT IGNORE INTO `employee_tag` (`employee_id`,`dept_id`,`tag_id`,`source`,`expire_date`,`remark`)
SELECT i.employee_id, i.dept_id, (SELECT id FROM tag_def WHERE tag_code = 'KEY_TALENT'), 'RULE', NULL,
       '九宫格核心区自动打标'
FROM talent_review_item i
JOIN talent_review rv ON rv.id = i.review_id AND rv.review_no = 'PD2026H1'
WHERE i.deleted = 0 AND i.is_key_talent = 1;

INSERT IGNORE INTO `employee_tag` (`employee_id`,`dept_id`,`tag_id`,`source`,`expire_date`,`remark`)
SELECT e.id, e.dept_id, (SELECT id FROM tag_def WHERE tag_code = 'TECH_CORE'), 'RULE', NULL,
       '研发中心自动打标'
FROM employee e WHERE e.deleted = 0 AND e.status <> 3 AND e.dept_id = 2;

INSERT IGNORE INTO `employee_tag` (`employee_id`,`dept_id`,`tag_id`,`source`,`expire_date`,`remark`)
SELECT e.id, e.dept_id, (SELECT id FROM tag_def WHERE tag_code = 'LONG_TENURE'), 'RULE', NULL,
       '司龄满 10 年'
FROM employee e WHERE e.deleted = 0 AND e.status <> 3 AND e.hire_date <= '2016-01-01';

INSERT IGNORE INTO `employee_tag` (`employee_id`,`dept_id`,`tag_id`,`source`,`expire_date`,`remark`)
SELECT e.id, e.dept_id, (SELECT id FROM tag_def WHERE tag_code = 'NEW_HIRE'), 'RULE', NULL,
       '入职未满一年'
FROM employee e WHERE e.deleted = 0 AND e.status <> 3 AND e.hire_date >= '2025-11-01';

INSERT IGNORE INTO `employee_tag` (`employee_id`,`dept_id`,`tag_id`,`source`,`expire_date`,`remark`)
SELECT e.id, e.dept_id, (SELECT id FROM tag_def WHERE tag_code = 'MENTOR'), 'RULE', NULL,
       '工龄 8 年以上可承担带教'
FROM employee e WHERE e.deleted = 0 AND e.status <> 3 AND e.work_years >= 8;

-- ---------- 10. 导入批次与失败行 ----------
INSERT IGNORE INTO `import_batch`
(`batch_no`,`biz_type`,`file_name`,`total_rows`,`success_rows`,`failed_rows`,`status`,
 `operator_id`,`operator_name`,`remark`) VALUES
  ('IMP20261020001','EMPLOYEE','2026Q4_员工档案.xlsx',12,9,3,2,1,'系统管理员','含 3 行校验失败'),
  ('IMP20261025002','EMPLOYEE','研发中心_补录.xlsx',30,30,0,1,1,'系统管理员','全部成功'),
  ('IMP20261101003','CERTIFICATE','员工证书_批量登记.xlsx',8,5,3,2,1,'系统管理员','证书编号重复 3 行');

INSERT INTO `import_batch_row`
(`batch_id`,`row_no`,`employee_no`,`employee_name`,`field_name`,`error_msg`,`raw_data`)
SELECT b.id, 5, 'E9301', '李承泽', 'deptName', '部门不存在：智能制造部', 'E9301|李承泽|智能制造部|算法工程师'
FROM import_batch b WHERE b.batch_no = 'IMP20261020001' AND b.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM import_batch_row r WHERE r.batch_id = b.id AND r.row_no = 5);

INSERT INTO `import_batch_row`
(`batch_id`,`row_no`,`employee_no`,`employee_name`,`field_name`,`error_msg`,`raw_data`)
SELECT b.id, 8, 'E9302', '周雨萱', 'phone', '手机号格式不正确：123456', 'E9302|周雨萱|研发中心|123456'
FROM import_batch b WHERE b.batch_no = 'IMP20261020001' AND b.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM import_batch_row r WHERE r.batch_id = b.id AND r.row_no = 8);

INSERT INTO `import_batch_row`
(`batch_id`,`row_no`,`employee_no`,`employee_name`,`field_name`,`error_msg`,`raw_data`)
SELECT b.id, 11, 'E9100', '陈子墨', 'employeeNo', '工号重复：E9100', 'E9100|陈子墨|研发中心|开发工程师'
FROM import_batch b WHERE b.batch_no = 'IMP20261020001' AND b.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM import_batch_row r WHERE r.batch_id = b.id AND r.row_no = 11);

INSERT INTO `import_batch_row`
(`batch_id`,`row_no`,`employee_no`,`employee_name`,`field_name`,`error_msg`,`raw_data`)
SELECT b.id, 3, 'E9501', '王思远', 'certNo', '证书编号重复：CERT-00001-01', 'E9501|王思远|PMP|CERT-00001-01'
FROM import_batch b WHERE b.batch_no = 'IMP20261101003' AND b.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM import_batch_row r WHERE r.batch_id = b.id AND r.row_no = 3);

INSERT INTO `import_batch_row`
(`batch_id`,`row_no`,`employee_no`,`employee_name`,`field_name`,`error_msg`,`raw_data`)
SELECT b.id, 5, 'E9502', '刘佳宁', 'expireDate', '到期日期格式应为 yyyy-MM-dd：2029/13/01', 'E9502|刘佳宁|软考|2029/13/01'
FROM import_batch b WHERE b.batch_no = 'IMP20261101003' AND b.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM import_batch_row r WHERE r.batch_id = b.id AND r.row_no = 5);

INSERT INTO `import_batch_row`
(`batch_id`,`row_no`,`employee_no`,`employee_name`,`field_name`,`error_msg`,`raw_data`)
SELECT b.id, 7, 'E9503', '赵一鸣', 'employeeNo', '工号不存在：E9503', 'E9503|赵一鸣|英语专八|CERT-00009-01'
FROM import_batch b WHERE b.batch_no = 'IMP20261101003' AND b.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM import_batch_row r WHERE r.batch_id = b.id AND r.row_no = 7);
