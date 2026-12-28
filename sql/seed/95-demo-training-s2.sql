-- =============================================================
-- S2 培育演示数据：培训项目 / 报名 / 场次 / 签到 / 柯氏四级 / 认证学分 / 导师带教
-- 执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev < sql/seed/95-demo-training-s2.sql
-- 说明：基于现有 486 名在职员工与 50 门课程派生，固定可复现
-- 幂等：唯一键用 INSERT IGNORE；批次类按项目/关系整体守卫
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 1. 培训项目 ----------
INSERT IGNORE INTO `training_program`
(`program_no`,`program_name`,`program_type`,`dept_id`,`course_id`,`owner_id`,`trainer`,
 `start_date`,`end_date`,`location`,`budget`,`actual_cost`,`target_num`,`status`,`description`) VALUES
  ('PX202601','新员工融入训练营','INNER',6,1,1,'李静','2026-03-02','2026-03-20','总部 301 培训室',18000,16200,30,3,'入职 1 年内员工必修'),
  ('PX202602','研发效能提升班','INNER',2,12,1,'张工','2026-09-01','2026-12-15','研发中心 5F',26000,0,40,2,'聚焦代码质量与工程效率'),
  ('PX202603','产品经理进阶营','EXTERNAL',3,18,1,'外部讲师王老师','2026-11-10','2026-12-20','线上直播',32000,0,25,1,'需求洞察与数据驱动'),
  ('PX202604','销售铁军训练营','INNER',5,25,1,'赵总','2026-04-06','2026-04-24','销售中心 2F',15000,13800,35,3,'大客户谈判与客情维护'),
  ('PX202605','数据分析实战班','ONLINE',11,31,1,'陈老师','2026-12-01','2027-01-20','线上学习平台',12000,0,30,0,'SQL + 可视化 + 业务分析'),
  ('PX202606','管理者领导力班','EXTERNAL',1,40,1,'外部教练刘老师','2026-05-10','2026-06-28','总部 401',45000,0,20,4,'因预算调整取消');

-- ---------- 2. 报名与学员（每开展项目 20 人，按项目状态生成进度） ----------
INSERT INTO `training_enrollment`
(`program_id`,`employee_id`,`dept_id`,`employee_name`,`source`,`enroll_time`,`status`,`score`,`completed_at`,`remark`)
SELECT x.pid, x.eid, x.did, x.ename, 'ASSIGN', '2026-03-01 09:00:00',
       CASE
         WHEN x.pstatus = 3 THEN CASE WHEN MOD(x.eid, 20) < 3 THEN 2 ELSE 4 END
         WHEN x.pstatus = 2 THEN CASE WHEN MOD(x.eid, 20) < 6 THEN 1 ELSE 2 END
         WHEN x.pstatus = 1 THEN 1
         ELSE 3
       END,
       CASE WHEN x.pstatus = 3 AND MOD(x.eid, 20) >= 3 THEN ROUND(78 + MOD(x.eid, 21), 2) ELSE NULL END,
       CASE WHEN x.pstatus = 3 AND MOD(x.eid, 20) >= 3 THEN TIMESTAMP(x.edate, '17:00:00') ELSE NULL END,
       '演示报名'
FROM (
  SELECT p.id pid, e.id eid, e.dept_id did, e.name ename, p.status pstatus, p.end_date edate,
         ROW_NUMBER() OVER (PARTITION BY p.id ORDER BY e.id) rn
  FROM training_program p
  JOIN employee e ON e.dept_id = p.dept_id AND e.deleted = 0 AND e.status <> 3
  WHERE p.deleted = 0
) x
WHERE x.rn <= 20
  AND x.pstatus IN (1, 2, 3)
  AND NOT EXISTS (SELECT 1 FROM training_enrollment en WHERE en.program_id = x.pid);

-- ---------- 3. 场次（每项目 2 场，仅已开展/已结项项目为已结束） ----------
INSERT INTO `training_session`
(`program_id`,`session_no`,`session_name`,`course_id`,`trainer`,`start_time`,`end_time`,`location`,`hours`,`status`)
SELECT p.id, 'S1', CONCAT(p.program_name, '·第 1 场'), p.course_id, p.trainer,
       TIMESTAMP(p.start_date, '09:00:00'), TIMESTAMP(p.start_date, '12:00:00'),
       p.location, 3.0, CASE WHEN p.status IN (2, 3) THEN 2 ELSE 0 END
FROM training_program p
WHERE p.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM training_session s WHERE s.program_id = p.id AND s.session_no = 'S1');

INSERT INTO `training_session`
(`program_id`,`session_no`,`session_name`,`course_id`,`trainer`,`start_time`,`end_time`,`location`,`hours`,`status`)
SELECT p.id, 'S2', CONCAT(p.program_name, '·第 2 场'), p.course_id, p.trainer,
       TIMESTAMP(DATE_ADD(p.start_date, INTERVAL 7 DAY), '14:00:00'),
       TIMESTAMP(DATE_ADD(p.start_date, INTERVAL 7 DAY), '17:00:00'),
       p.location, 3.0, CASE WHEN p.status = 3 THEN 2 ELSE 0 END
FROM training_program p
WHERE p.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM training_session s WHERE s.program_id = p.id AND s.session_no = 'S2');

-- ---------- 4. 签到（已结束场次 × 有效报名） ----------
INSERT IGNORE INTO `training_attendance`
(`session_id`,`program_id`,`employee_id`,`dept_id`,`employee_name`,`status`,`checkin_time`,`remark`)
SELECT s.id, e.program_id, e.employee_id, e.dept_id, e.employee_name,
       CASE WHEN MOD(e.employee_id + s.id, 13) = 0 THEN 3
            WHEN MOD(e.employee_id + s.id, 7) = 0 THEN 2
            WHEN MOD(e.employee_id + s.id, 11) = 0 THEN 4
            ELSE 1 END,
       TIMESTAMP(s.start_time, '00:05:00'),
       CASE WHEN MOD(e.employee_id + s.id, 13) = 0 THEN '缺席未签到' ELSE NULL END
FROM training_enrollment e
JOIN training_session s ON s.program_id = e.program_id
JOIN training_program p ON p.id = e.program_id
WHERE e.deleted = 0 AND s.deleted = 0 AND e.status <> 3
  AND s.status = 2 AND p.status IN (2, 3);

-- ---------- 5. 柯氏四级评估（每结项项目 10 人，评估日期晚于项目结束） ----------
INSERT INTO `training_evaluation`
(`program_id`,`employee_id`,`dept_id`,`employee_name`,`l1_score`,`l2_score`,`l3_score`,`l4_value`,`roi`,`evaluated_at`,`comment`)
SELECT x.pid, x.eid, x.did, x.ename,
       ROUND(80 + MOD(x.eid, 16), 2),
       ROUND(75 + MOD(x.eid, 20), 2),
       ROUND(70 + MOD(x.eid, 25), 2),
       ROUND(60 + MOD(x.eid, 45), 2),
       ROUND(MOD(x.eid * 7, 180) + 40, 2),
       DATE_ADD(x.edate, INTERVAL 30 DAY),
       'L1 满意度良好，L3 行为转化待跟踪'
FROM (
  SELECT p.id pid, e.id eid, e.dept_id did, e.name ename, p.end_date edate,
         ROW_NUMBER() OVER (PARTITION BY p.id ORDER BY e.id) rn
  FROM training_program p
  JOIN training_enrollment en ON en.program_id = p.id AND en.status = 4 AND en.deleted = 0
  JOIN employee e ON e.id = en.employee_id
  WHERE p.deleted = 0 AND p.status = 3
) x
WHERE x.rn <= 10
  AND NOT EXISTS (SELECT 1 FROM training_evaluation ev WHERE ev.program_id = x.pid);

UPDATE training_program p SET p.enrolled_num = (
  SELECT COUNT(*) FROM training_enrollment e
  WHERE e.program_id = p.id AND e.status IN (1,2,4) AND e.deleted = 0
) WHERE p.deleted = 0;

-- ---------- 6. 认证项目 ----------
INSERT IGNORE INTO `certification`
(`cert_code`,`cert_name`,`cert_type`,`issuer`,`level`,`credit`,`valid_months`,`description`,`status`) VALUES
  ('PMP','PMP 项目管理专业人士','PRO','PMI','高级',12,36,'项目管理国际认证',1),
  ('PM_CHINA','信息系统项目管理师','PRO','工信部','高级',10,36,'软考高级资格',1),
  ('SOFT_DESIGNER','软件设计师','PRO','工信部','中级',8,0,'软考中级资格，长期有效',1),
  ('HR_MANAGER','人力资源管理师','PRO','人社部','二级',8,36,'人力资源管理职业资格',1),
  ('CPA','注册会计师','PRO','财政部','执业',12,0,'财务审计执业资格',1),
  ('TEM8','英语专业八级','LANG','教育部','高级',6,0,'英语语言能力认证',1),
  ('CDA','数据分析师','PRO','CDA 协会','中级',8,24,'数据分析职业认证',1),
  ('LEADERSHIP','管理者领导力认证','LEADERSHIP','内部人才发展中心','高级',10,36,'公司内部领导力认证',1);

-- ---------- 7. 员工认证（约半数员工持证） ----------
INSERT IGNORE INTO `employee_certification`
(`employee_id`,`dept_id`,`certification_id`,`cert_name`,`cert_no`,`issue_date`,`expire_date`,`status`,`credit_earned`,`remark`)
SELECT e.id, e.dept_id, c.id, c.cert_name,
       CONCAT('EC-', LPAD(e.id, 5, '0'), '-', c.id),
       DATE_SUB('2026-06-30', INTERVAL MOD(e.id, 24) MONTH),
       CASE WHEN c.valid_months = 0 THEN NULL
            ELSE DATE_ADD(DATE_SUB('2026-06-30', INTERVAL MOD(e.id, 24) MONTH), INTERVAL c.valid_months MONTH) END,
       CASE WHEN MOD(e.id, 5) = 0 THEN 2 ELSE 1 END,
       c.credit, '在职期间取得'
FROM employee e
JOIN certification c ON c.id = 1 + MOD(e.id, 8) AND c.deleted = 0
WHERE e.deleted = 0 AND e.status <> 3 AND MOD(e.id, 2) = 0;

-- ---------- 8. 学分记录（课程学分只来自已完成报名，与培训业务强关联） ----------
INSERT INTO `credit_record`
(`employee_id`,`dept_id`,`source_type`,`source_id`,`credit`,`year`,`reason`,`record_date`)
SELECT e.employee_id, e.dept_id, 'COURSE', COALESCE(p.course_id, 0), 4 + MOD(e.employee_id, 8),
       YEAR(e.completed_at), '完成培训项目课程', DATE(e.completed_at)
FROM training_enrollment e
JOIN training_program p ON p.id = e.program_id
WHERE e.deleted = 0 AND e.status = 4 AND e.completed_at IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM credit_record c WHERE c.source_type = 'COURSE');

INSERT INTO `credit_record`
(`employee_id`,`dept_id`,`source_type`,`source_id`,`credit`,`year`,`reason`,`record_date`)
SELECT ec.employee_id, ec.dept_id, 'CERT', ec.certification_id, ec.credit_earned, YEAR(ec.issue_date),
       CONCAT('取得认证：', ec.cert_name), ec.issue_date
FROM employee_certification ec
WHERE ec.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM credit_record c WHERE c.source_type = 'CERT');

-- ---------- 9. 导师关系（20 对） ----------
INSERT INTO `mentor_relation`
(`mentor_id`,`mentee_id`,`dept_id`,`mentor_name`,`mentee_name`,`skill_ids`,`match_score`,
 `relation_type`,`start_date`,`status`)
SELECT m.id, t.id, t.dept_id, m.name, t.name, '1,2,3',
       70 + MOD(s.n * 3, 25), 'OFFICIAL', '2026-04-01', 1
FROM (
  SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
  UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
  UNION ALL SELECT 10 UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14
  UNION ALL SELECT 15 UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19
) s
JOIN employee m ON m.id = 1 + s.n * 10 AND m.deleted = 0 AND m.status <> 3
JOIN employee t ON t.id = 6 + s.n * 10 AND t.deleted = 0 AND t.status <> 3
WHERE NOT EXISTS (SELECT 1 FROM mentor_relation r);

-- ---------- 10. 带教计划（每对 3 阶段） ----------
INSERT INTO `mentor_plan`
(`relation_id`,`stage_no`,`stage_name`,`objective`,`action`,`start_date`,`end_date`,`status`,`progress`,`remark`)
SELECT r.id, s.n,
       ELT(s.n, '阶段一：岗位融入', '阶段二：能力补强', '阶段三：独立交付'),
       ELT(s.n, '熟悉团队与业务规范', '掌握核心技能并完成专项练习', '独立负责一个完整任务'),
       ELT(s.n, '每周一次复盘 + 岗位手册学习', '技能专项训练 + 代码/方案评审', '独立交付 + 成果答辩'),
       DATE_ADD(r.start_date, INTERVAL (s.n - 1) * 60 DAY),
       DATE_ADD(r.start_date, INTERVAL s.n * 60 - 1 DAY),
       CASE s.n WHEN 1 THEN 2 WHEN 2 THEN 1 ELSE 0 END,
       CASE s.n WHEN 1 THEN 100 WHEN 2 THEN 60 ELSE 0 END,
       '演示带教计划'
FROM mentor_relation r
CROSS JOIN (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3) s
WHERE r.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM mentor_plan p WHERE p.relation_id = r.id AND p.stage_no = s.n);

-- ---------- 11. 带教评价（每对前两阶段） ----------
INSERT INTO `mentor_evaluation`
(`relation_id`,`stage_no`,`mentor_score`,`mentee_score`,`comment`,`evaluated_at`)
SELECT r.id, s.n,
       ROUND(80 + MOD(r.id * s.n, 18), 2),
       ROUND(78 + MOD(r.id * s.n, 20), 2),
       ELT(s.n, '融入顺利，学习主动', '技能提升明显，可进入下一阶段'),
       DATE_ADD(r.start_date, INTERVAL s.n * 60 - 1 DAY)
FROM mentor_relation r
CROSS JOIN (SELECT 1 n UNION ALL SELECT 2) s
WHERE r.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM mentor_evaluation e WHERE e.relation_id = r.id AND e.stage_no = s.n);
