-- =============================================================
-- S1 扩展演示数据（数据底座 / 二 / 三，可重复执行）
-- 执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev < sql/seed/92-demo-s1-ext.sql
-- 说明：全部基于现有 500 名员工 / 12 部门 / 岗位 / 技能派生，不新增真实个人数据
-- 幂等：有唯一键用 INSERT IGNORE，无唯一键用 NOT EXISTS 守卫
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 1. 职位族与职级 ----------
INSERT IGNORE INTO `job_family` (`family_code`,`family_name`,`description`,`sort_no`,`status`) VALUES
  ('TECH','技术族','研发、测试、运维等技术岗位','1',1),
  ('PM','产品族','产品、设计、运营等岗位','2',1),
  ('FUNC','职能族','人力、财务、行政、法务等岗位','3',1),
  ('MGMT','管理族','各级管理岗位','4',1);

INSERT IGNORE INTO `job_grade` (`grade_code`,`grade_name`,`job_family_id`,`series`,`level_no`,`min_salary`,`max_salary`,`description`) VALUES
  ('P3','P3 初级工程师',(SELECT id FROM job_family WHERE family_code='TECH'),'P',3,12000,18000,'执行既定任务'),
  ('P4','P4 工程师',(SELECT id FROM job_family WHERE family_code='TECH'),'P',4,16000,24000,'独立负责模块'),
  ('P5','P5 高级工程师',(SELECT id FROM job_family WHERE family_code='TECH'),'P',5,22000,32000,'负责子系统'),
  ('P6','P6 技术专家',(SELECT id FROM job_family WHERE family_code='TECH'),'P',6,30000,45000,'跨团队技术方案'),
  ('P7','P7 资深专家',(SELECT id FROM job_family WHERE family_code='TECH'),'P',7,40000,60000,'技术架构与标准'),
  ('M1','M1 主管',(SELECT id FROM job_family WHERE family_code='MGMT'),'M',1,18000,26000,'一线团队管理'),
  ('M2','M2 经理',(SELECT id FROM job_family WHERE family_code='MGMT'),'M',2,25000,35000,'部门管理'),
  ('M3','M3 总监',(SELECT id FROM job_family WHERE family_code='MGMT'),'M',3,35000,50000,'多团队管理'),
  ('M4','M4 副总裁',(SELECT id FROM job_family WHERE family_code='MGMT'),'M',4,50000,80000,'业务线管理');

-- ---------- 2. 部门年度编制 ----------
INSERT IGNORE INTO `department_headcount` (`dept_id`,`year`,`headcount`,`onboard_count`,`gap_num`,`remark`)
SELECT d.id, 2026,
       COALESCE((SELECT SUM(p.headcount) FROM position p WHERE p.dept_id=d.id AND p.status=1 AND p.deleted=0),0),
       (SELECT COUNT(*) FROM employee e WHERE e.dept_id=d.id AND e.status<>3 AND e.deleted=0),
       0, '演示数据：按岗位编制汇总'
FROM department d WHERE d.deleted=0;
UPDATE department_headcount SET gap_num=GREATEST(0,headcount-onboard_count) WHERE year=2026;

-- ---------- 3. 员工扩展档案 ----------
INSERT INTO `employee_job_history` (`employee_id`,`dept_id`,`position_id`,`grade_code`,`start_date`,`change_type`,`remark`)
SELECT e.id, e.dept_id, e.position_id, 'P4', e.hire_date, 'HIRE', '入职建立任职记录'
FROM employee e
WHERE e.deleted=0 AND e.hire_date IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM employee_job_history h
                  WHERE h.employee_id=e.id AND h.end_date IS NULL AND h.deleted=0);

INSERT INTO `employee_education` (`employee_id`,`dept_id`,`school`,`major`,`degree`,`start_date`,`end_date`,`is_fulltime`)
SELECT e.id, e.dept_id,
       ELT(1+MOD(e.id,5),'华东理工大学','南京大学','武汉大学','西安交通大学','中山大学'),
       ELT(1+MOD(e.id,4),'计算机科学与技术','工商管理','人力资源管理','软件工程'),
       ELT(1+MOD(e.id,4),'本科','硕士','本科','博士'),
       DATE_SUB(e.hire_date, INTERVAL 4 YEAR), DATE_SUB(e.hire_date, INTERVAL 1 DAY), 1
FROM employee e
WHERE e.deleted=0 AND e.hire_date IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM employee_education ed WHERE ed.employee_id=e.id AND ed.deleted=0);

INSERT IGNORE INTO `employee_contract` (`employee_id`,`dept_id`,`contract_no`,`contract_type`,`start_date`,`end_date`,`status`,`remark`)
SELECT e.id, e.dept_id, CONCAT('HT2026',LPAD(e.id,5,'0')), 'FIXED', e.hire_date, '2028-12-31', 1, '演示合同'
FROM employee e WHERE e.deleted=0 AND e.hire_date IS NOT NULL;

-- ---------- 4. 员工异动 ----------
INSERT IGNORE INTO `employee_movement`
(`movement_no`,`employee_id`,`employee_name`,`movement_type`,`from_dept_id`,`to_dept_id`,
 `from_position_id`,`to_position_id`,`from_grade_code`,`to_grade_code`,`effective_date`,
 `reason`,`status`,`applicant_id`,`approver_id`,`approve_time`,`remark`)
SELECT CONCAT('YD202611',LPAD(e.id,4,'0')), e.id, e.name,
       ELT(1+MOD(e.id,5),'TRANSFER','REGULAR','PROMOTION','ONBOARD','LEAVE'),
       e.dept_id, IF(MOD(e.id,5)=4,NULL,e.dept_id), e.position_id, e.position_id, 'P4', 'P5',
       '2026-10-15', '演示异动：组织调整与人才流动',
       MOD(e.id,4), 1, IF(MOD(e.id,4)=3,NULL,1), IF(MOD(e.id,4)=3,NULL,'2026-10-16 10:00:00'),
       'S1 演示数据'
FROM employee e WHERE e.deleted=0 AND e.id BETWEEN 1 AND 24;

-- ---------- 5. 数据质量 ----------
INSERT IGNORE INTO `data_quality_rule`
(`rule_code`,`rule_name`,`target_table`,`target_field`,`rule_type`,`rule_expr`,`severity`,`enabled`,`remark`) VALUES
  ('EMP_PHONE_NULL','员工手机号缺失','employee','phone','NULL',NULL,2,1,'联系方式不完整'),
  ('EMP_EMAIL_NULL','员工邮箱缺失','employee','email','NULL',NULL,1,1,'通知渠道不完整'),
  ('EMP_EDUCATION_NULL','员工学历缺失','employee','education','NULL',NULL,2,1,'影响人才盘点'),
  ('EMP_POSITION_NULL','员工岗位缺失','employee','position_id','NULL',NULL,3,1,'组织归属异常'),
  ('CONTRACT_MISSING','劳动合同缺失','employee_contract','contract_no','EXIST',NULL,3,1,'合同档案缺失'),
  ('EMAIL_FORMAT','邮箱格式不规范','employee','email','REGEX','^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$',2,1,'格式校验');

INSERT INTO `data_quality_issue`
(`rule_id`,`dept_id`,`employee_id`,`target_table`,`target_id`,`field_name`,`issue_desc`,
 `severity`,`status`,`fix_time`,`fix_by`,`scan_batch`)
SELECT r.id, e.dept_id, e.id, r.target_table, e.id, r.target_field,
       CONCAT(r.rule_name,'：',e.name,'（',e.employee_no,'）'),
       r.severity, MOD(e.id,3),
       IF(MOD(e.id,3)=1,'2026-10-20 09:00:00',NULL),
       IF(MOD(e.id,3)=1,1,NULL), 'SEED20261102'
FROM employee e
JOIN data_quality_rule r ON r.rule_code=ELT(1+MOD(e.id,4),'EMP_PHONE_NULL','EMP_EMAIL_NULL','EMP_EDUCATION_NULL','EMP_POSITION_NULL')
WHERE e.deleted=0 AND e.id BETWEEN 1 AND 30
  AND NOT EXISTS (SELECT 1 FROM data_quality_issue i
                  WHERE i.rule_id=r.id AND i.employee_id=e.id AND i.scan_batch='SEED20261102');

-- ---------- 6. 数据字典 ----------
INSERT IGNORE INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`,`status`) VALUES
  ('education','学历','专科/本科/硕士/博士',1),
  ('employee_status','员工状态','在职/试用/待离职/离职',1),
  ('movement_type','异动类型','入职/转正/调动/晋升/离职',1),
  ('promotion_level','晋升职级','P/M 序列职级',1),
  ('training_type','培训类型','组织/部门/个人',1),
  ('risk_level','风险等级','提示/警告/高危',1);

INSERT IGNORE INTO `sys_dict_item` (`dict_type_id`,`item_value`,`item_label`,`sort_no`,`status`) VALUES
  ((SELECT id FROM sys_dict_type WHERE dict_code='education'),'1','专科',1,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='education'),'2','本科',2,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='education'),'3','硕士',3,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='education'),'4','博士',4,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='employee_status'),'1','在职',1,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='employee_status'),'2','试用',2,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='employee_status'),'3','待离职',3,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='employee_status'),'4','离职',4,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='movement_type'),'ONBOARD','入职',1,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='movement_type'),'REGULAR','转正',2,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='movement_type'),'TRANSFER','调动',3,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='movement_type'),'PROMOTION','晋升',4,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='movement_type'),'LEAVE','离职',5,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='promotion_level'),'P4','P4 工程师',1,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='promotion_level'),'P5','P5 高级工程师',2,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='promotion_level'),'P6','P6 技术专家',3,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='promotion_level'),'M1','M1 主管',4,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='promotion_level'),'M2','M2 经理',5,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='training_type'),'ORG','组织级',1,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='training_type'),'DEPT','部门级',2,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='training_type'),'INDIVIDUAL','个人级',3,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='risk_level'),'1','提示',1,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='risk_level'),'2','警告',2,1),
  ((SELECT id FROM sys_dict_type WHERE dict_code='risk_level'),'3','高危',3,1);

-- ---------- 7. 胜任力模型 ----------
INSERT IGNORE INTO `competency_model`
(`model_code`,`model_name`,`job_family_id`,`series`,`version`,`status`,`description`) VALUES
  ('TECH_P_V1','技术专业序列胜任力模型',(SELECT id FROM job_family WHERE family_code='TECH'),'P','v1.0',1,'研发专业能力与工程素养'),
  ('TECH_M_V1','技术管理序列胜任力模型',(SELECT id FROM job_family WHERE family_code='TECH'),'M','v1.0',1,'技术团队管理与项目交付'),
  ('PM_P_V1','产品序列胜任力模型',(SELECT id FROM job_family WHERE family_code='PM'),'P','v1.0',1,'产品规划与数据驱动'),
  ('FUNC_P_V1','职能序列胜任力模型',(SELECT id FROM job_family WHERE family_code='FUNC'),'P','v1.0',0,'通用职能能力与协作');

INSERT INTO `competency_model_item`
(`model_id`,`item_type`,`skill_id`,`item_name`,`required_level`,`weight`,`item_desc`,`sort_no`)
SELECT m.id, x.item_type, x.skill_id, x.item_name, x.required_level, x.weight, x.item_desc, x.sort_no
FROM competency_model m
JOIN (
  SELECT 'TECH_P_V1' AS model_code,'SKILL' AS item_type,1 AS skill_id,'Java' AS item_name,4 AS required_level,30 AS weight,'核心开发语言' AS item_desc,1 AS sort_no
  UNION ALL SELECT 'TECH_P_V1','SKILL',2,'Spring Boot',4,25,'服务端框架',2
  UNION ALL SELECT 'TECH_P_V1','SKILL',3,'MySQL',3,25,'数据存储与优化',3
  UNION ALL SELECT 'TECH_P_V1','SKILL',4,'Redis',3,20,'缓存与高并发',4
  UNION ALL SELECT 'TECH_M_V1','COMPETENCY',NULL,'团队管理',4,35,'目标拆解与团队激励',1
  UNION ALL SELECT 'TECH_M_V1','COMPETENCY',NULL,'项目管理',4,30,'进度、质量与风险管理',2
  UNION ALL SELECT 'TECH_M_V1','SKILL',1,'Java',3,20,'技术判断力',3
  UNION ALL SELECT 'TECH_M_V1','SKILL',2,'Spring Boot',3,15,'架构评审',4
  UNION ALL SELECT 'PM_P_V1','COMPETENCY',NULL,'产品规划',4,40,'需求洞察与路线图',1
  UNION ALL SELECT 'PM_P_V1','COMPETENCY',NULL,'数据分析',4,30,'指标设计与归因',2
  UNION ALL SELECT 'PM_P_V1','SKILL',41,'SQL 优化',3,15,'数据取数能力',3
  UNION ALL SELECT 'PM_P_V1','SKILL',49,'PPT 表达',3,15,'方案汇报',4
  UNION ALL SELECT 'FUNC_P_V1','COMPETENCY',NULL,'沟通协作',4,35,'跨部门协同',1
  UNION ALL SELECT 'FUNC_P_V1','SKILL',48,'Excel 数据处理',3,25,'数据整理',2
  UNION ALL SELECT 'FUNC_P_V1','SKILL',49,'PPT 表达',3,20,'汇报呈现',3
  UNION ALL SELECT 'FUNC_P_V1','COMPETENCY',NULL,'流程管理',3,20,'制度与流程优化',4
) x ON x.model_code=m.model_code
WHERE NOT EXISTS (SELECT 1 FROM competency_model_item i
                  WHERE i.model_id=m.id AND i.item_name=x.item_name AND i.deleted=0);

-- ---------- 8. 继任计划与就绪度 ----------
INSERT IGNORE INTO `succession_plan`
(`plan_no`,`plan_name`,`year`,`dept_id`,`key_position_id`,`target_num`,`ready_num`,`achievement_rate`,`status`,`owner_id`,`remark`)
SELECT CONCAT('JHRC2026',LPAD(kp.id,3,'0')), CONCAT('2026 年关键岗位继任计划-',kp.id), 2026, kp.dept_id, kp.id,
       3, 0, 0, IF(MOD(kp.id,3)=0,2,1), 1, '演示数据：年度继任计划'
FROM key_position kp WHERE kp.id BETWEEN 1 AND 6;

INSERT IGNORE INTO `succession_plan_candidate`
(`plan_id`,`employee_id`,`dept_id`,`readiness`,`readiness_score`,`action_plan`,`target_date`,`status`,`remark`)
SELECT p.id, c.candidate_id, c.dept_id, c.readiness, c.total_score,
       CASE c.readiness WHEN 'IMMEDIATE' THEN '安排影子交接与关键项目共担'
            WHEN 'TWO_YEAR' THEN '系统培养 + 跨部门轮岗 + 导师带教'
            ELSE '岗位轮换 + 专项训练 + 季度复盘' END,
       DATE_ADD('2026-10-01', INTERVAL CASE c.readiness WHEN 'IMMEDIATE' THEN 30 WHEN 'TWO_YEAR' THEN 730 ELSE 365 END DAY),
       IF(c.readiness='IMMEDIATE',3,1), c.reason
FROM succession_plan p
JOIN succession_candidate c ON c.key_position_id=p.key_position_id AND c.status=1
WHERE p.id IN (SELECT id FROM succession_plan WHERE plan_no LIKE 'JHRC2026%');

UPDATE succession_plan p SET
  p.ready_num=(SELECT COUNT(*) FROM succession_plan_candidate c WHERE c.plan_id=p.id AND c.status=3 AND c.deleted=0),
  p.achievement_rate=LEAST(100, ROUND((SELECT COUNT(*) FROM succession_plan_candidate c WHERE c.plan_id=p.id AND c.status=3 AND c.deleted=0)*100/p.target_num,2))
WHERE p.plan_no LIKE 'JHRC2026%';

INSERT INTO `succession_readiness_snapshot`
(`plan_id`,`dept_id`,`snapshot_date`,`candidate_total`,`ready_total`,`immediate_total`,`one_year_total`,`two_year_total`,`achievement_rate`)
SELECT p.id, p.dept_id, d.snap_date,
       (SELECT COUNT(*) FROM succession_plan_candidate c WHERE c.plan_id=p.id AND c.deleted=0),
       (SELECT COUNT(*) FROM succession_plan_candidate c WHERE c.plan_id=p.id AND c.status=3 AND c.deleted=0),
       (SELECT COUNT(*) FROM succession_plan_candidate c WHERE c.plan_id=p.id AND c.readiness='IMMEDIATE' AND c.deleted=0),
       (SELECT COUNT(*) FROM succession_plan_candidate c WHERE c.plan_id=p.id AND c.readiness='ONE_YEAR' AND c.deleted=0),
       (SELECT COUNT(*) FROM succession_plan_candidate c WHERE c.plan_id=p.id AND c.readiness='TWO_YEAR' AND c.deleted=0),
       p.achievement_rate
FROM succession_plan p
JOIN (SELECT '2026-09-01' AS snap_date UNION ALL SELECT '2026-10-01') d
WHERE p.plan_no LIKE 'JHRC2026%'
  AND NOT EXISTS (SELECT 1 FROM succession_readiness_snapshot s
                  WHERE s.plan_id=p.id AND s.snapshot_date=d.snap_date AND s.deleted=0);

-- ---------- 9. 留人措施与干预 ----------
INSERT IGNORE INTO `retention_measure`
(`measure_code`,`measure_name`,`measure_type`,`cost_estimate`,`duration_days`,`description`,`status`) VALUES
  ('PAY_MARKET','薪酬市场对标调薪','PAY',8000,30,'关键人才薪酬回归市场中位值',1),
  ('PAY_BONUS','专项保留奖金','PAY',12000,90,'分季度发放，绑定服务期',1),
  ('DEV_MENTOR','导师带教计划','DEVELOP',2000,90,'资深管理者一对一辅导',1),
  ('DEV_ROTATE','跨部门轮岗','DEVELOP',3000,180,'拓宽视野与能力边界',1),
  ('ENV_FLEX','弹性办公与远程','ENV',500,60,'改善工作方式与通勤压力',1),
  ('CARE_TALK','职业发展面谈','CARE',0,30,'主管一对一沟通发展诉求',1);

INSERT IGNORE INTO `churn_intervention`
(`intervention_no`,`warning_id`,`employee_id`,`dept_id`,`measure_id`,`measure_name`,
 `risk_score_before`,`risk_score_after`,`effect_rate`,`owner_id`,`start_date`,`plan_end_date`,`status`,`close_time`,`remark`)
SELECT CONCAT('YG202610',LPAD(w.id,4,'0')), w.id, w.employee_id, w.dept_id,
       m.id, m.measure_name, w.risk_score,
       IF(MOD(w.id,3)=0, GREATEST(0,w.risk_score-15), NULL),
       IF(MOD(w.id,3)=0, 30.00, NULL), 1, '2026-10-01',
       DATE_ADD('2026-10-01', INTERVAL m.duration_days DAY),
       CASE MOD(w.id,3) WHEN 0 THEN 1 WHEN 1 THEN 0 ELSE 2 END,
       IF(MOD(w.id,3)=0,'2026-10-31 18:00:00',NULL), '演示数据：预警转干预'
FROM churn_warning w
JOIN retention_measure m ON m.id=1+MOD(w.id,6)
WHERE w.id BETWEEN 9001 AND 9020;

INSERT INTO `churn_follow_up`
(`intervention_id`,`follow_day`,`follow_date`,`risk_score`,`effect_desc`,`operator_id`,`remark`)
SELECT i.id, d.follow_day, DATE_ADD(i.start_date, INTERVAL d.follow_day DAY),
       GREATEST(0, i.risk_score_before - d.follow_day*0.2),
       CONCAT(d.follow_day,' 天观察：风险分下降，状态稳定'), 1, '演示跟进'
FROM churn_intervention i
JOIN (SELECT 30 AS follow_day UNION ALL SELECT 60) d
WHERE i.intervention_no LIKE 'YG202610%'
  AND NOT EXISTS (SELECT 1 FROM churn_follow_up f
                  WHERE f.intervention_id=i.id AND f.follow_day=d.follow_day AND f.deleted=0);

-- ---------- 10. 培训需求 ----------
INSERT IGNORE INTO `training_need`
(`need_no`,`need_title`,`need_type`,`dept_id`,`position_id`,`employee_id`,`source`,
 `business_impact`,`coverage_num`,`urgency`,`cost_control`,`priority_score`,`priority_level`,
 `status`,`proposer_id`,`description`)
SELECT CONCAT('XQ20261102',LPAD(e.id,4,'0')),
       CONCAT(e.name,' 的能力提升需求'),
       ELT(1+MOD(e.id,3),'INDIVIDUAL','DEPT','ORG'),
       e.dept_id, e.position_id, e.id,
       ELT(1+MOD(e.id,3),'PERF','SKILL','COMPETENCE'),
       1+MOD(e.id,5), 5+MOD(e.id,30), 1+MOD(e.id,5), 1+MOD(e.id,5),
       ROUND(LEAST(100,
         (1+MOD(e.id,5))/5*40 + LEAST(5+MOD(e.id,30),50)/50*30
         + (1+MOD(e.id,5))/5*20 + (1+MOD(e.id,5))/5*10),2),
       CASE WHEN (1+MOD(e.id,5))/5*40 + LEAST(5+MOD(e.id,30),50)/50*30
                 + (1+MOD(e.id,5))/5*20 + (1+MOD(e.id,5))/5*10 >= 80 THEN 'P1'
            WHEN (1+MOD(e.id,5))/5*40 + LEAST(5+MOD(e.id,30),50)/50*30
                 + (1+MOD(e.id,5))/5*20 + (1+MOD(e.id,5))/5*10 >= 60 THEN 'P2'
            ELSE 'P3' END,
       MOD(e.id,4), 1, '演示数据：绩效/技能/胜任力三类需求来源'
FROM employee e
WHERE e.deleted=0 AND e.id IN (10,20,30,40,50,60,70,80,90,100,110,120,130,140,150,160,170,180,190,200);

-- ---------- 11. 晋升评审 ----------
INSERT IGNORE INTO `promotion_review`
(`review_no`,`review_name`,`year`,`dept_id`,`plan_id`,`target_position_id`,`target_level`,
 `review_date`,`pass_line`,`vote_ratio`,`status`,`chairman_id`,`remark`) VALUES
  ('PS2026001','研发中心技术经理晋升评审',2026,2,1,4,'M2','2026-11-10',75.00,66.67,2,160,'演示评审会'),
  ('PS2026002','研发中心研发总监晋升评审',2026,2,2,3,'M3','2026-11-12',75.00,66.67,1,40,'演示评审会');

INSERT IGNORE INTO `promotion_review_member`
(`review_id`,`dept_id`,`employee_id`,`role_type`,`score_weight`)
SELECT r.id, e.dept_id, e.id, IF(e.id=(SELECT MIN(x.id) FROM employee x WHERE x.id BETWEEN 1 AND 5),'CHAIR','MEMBER'), 1
FROM promotion_review r
JOIN employee e ON e.id BETWEEN 1 AND 5
WHERE r.review_no='PS2026001';
INSERT IGNORE INTO `promotion_review_member`
(`review_id`,`dept_id`,`employee_id`,`role_type`,`score_weight`)
SELECT r.id, e.dept_id, e.id, IF(e.id=(SELECT MIN(x.id) FROM employee x WHERE x.id BETWEEN 6 AND 9),'CHAIR','MEMBER'), 1
FROM promotion_review r
JOIN employee e ON e.id BETWEEN 6 AND 9
WHERE r.review_no='PS2026002';

INSERT IGNORE INTO `promotion_review_score`
(`review_id`,`member_id`,`member_employee_id`,`candidate_id`,`candidate_employee_id`,`dept_id`,`score`,`comment`)
SELECT r.id, m.id, m.employee_id, c.id, c.employee_id, c.dept_id,
       70 + MOD(c.id + m.id, 25), '演示评分'
FROM promotion_review r
JOIN promotion_review_member m ON m.review_id=r.id
JOIN promotion_candidate c ON c.plan_id=r.plan_id AND c.id IN (121,122,123,124,125)
WHERE r.review_no='PS2026001';
INSERT IGNORE INTO `promotion_review_score`
(`review_id`,`member_id`,`member_employee_id`,`candidate_id`,`candidate_employee_id`,`dept_id`,`score`,`comment`)
SELECT r.id, m.id, m.employee_id, c.id, c.employee_id, c.dept_id,
       70 + MOD(c.id + m.id, 25), '演示评分'
FROM promotion_review r
JOIN promotion_review_member m ON m.review_id=r.id
JOIN promotion_candidate c ON c.plan_id=r.plan_id AND c.id IN (161,162,163,164,165)
WHERE r.review_no='PS2026002';

INSERT IGNORE INTO `promotion_review_vote`
(`review_id`,`candidate_id`,`candidate_employee_id`,`dept_id`,`member_id`,`member_employee_id`,`vote`,`vote_time`,`remark`)
SELECT r.id, c.id, c.employee_id, c.dept_id, m.id, m.employee_id,
       IF(MOD(c.id+m.id,5)=0,'REJECT','PASS'), '2026-11-10 15:00:00', '演示票决'
FROM promotion_review r
JOIN promotion_review_member m ON m.review_id=r.id
JOIN promotion_candidate c ON c.plan_id=r.plan_id AND c.id IN (121,122,123,124,125)
WHERE r.review_no='PS2026001';

-- ---------- 12. 晋升流程 ----------
INSERT IGNORE INTO `promotion_flow`
(`flow_no`,`employee_id`,`dept_id`,`candidate_id`,`target_position_id`,`target_level`,
 `current_node`,`status`,`start_date`,`finish_date`,`initiator_id`,`remark`)
SELECT CONCAT('PSLC2026',LPAD(e.id,3,'0')), e.id, e.dept_id, NULL, e.position_id, 'P5',
       CASE MOD(e.id,3) WHEN 1 THEN 'REVIEW' WHEN 2 THEN 'REVIEW' ELSE 'EFFECTIVE' END,
       CASE MOD(e.id,3) WHEN 1 THEN 0 WHEN 2 THEN 2 ELSE 1 END,
       '2026-09-01', IF(MOD(e.id,3)=1,NULL,'2026-10-15'), 1, '演示晋升流程'
FROM employee e WHERE e.deleted=0 AND e.id BETWEEN 1 AND 12;

INSERT INTO `promotion_flow_node`
(`flow_id`,`node_code`,`node_name`,`seq_no`,`status`,`handler_id`,`handle_time`,`comment`)
SELECT f.id, n.node_code, n.node_name, n.seq_no,
       CASE WHEN f.status=1 THEN 1
            WHEN f.status=2 AND n.seq_no<=3 THEN 1
            WHEN f.status=0 AND n.seq_no<=2 THEN 1 ELSE 0 END,
       CASE WHEN f.status=1 OR (f.status=2 AND n.seq_no<=3) OR (f.status=0 AND n.seq_no<=2) THEN 1 END,
       CASE WHEN f.status=1 OR (f.status=2 AND n.seq_no<=3) OR (f.status=0 AND n.seq_no<=2) THEN '2026-10-01 10:00:00' END,
       '演示节点处理'
FROM promotion_flow f
JOIN (SELECT 'NOMINATE' AS node_code,'提名' AS node_name,1 AS seq_no
      UNION ALL SELECT 'QUALIFY','资格审查',2
      UNION ALL SELECT 'REVIEW','评审',3
      UNION ALL SELECT 'PUBLICITY','公示',4
      UNION ALL SELECT 'EFFECTIVE','生效',5) n
WHERE f.flow_no LIKE 'PSLC2026%'
  AND NOT EXISTS (SELECT 1 FROM promotion_flow_node x
                  WHERE x.flow_id=f.id AND x.node_code=n.node_code AND x.deleted=0);

-- ---------- 13. 收尾校验 ----------
SELECT 'extension_seed_done' AS result;
