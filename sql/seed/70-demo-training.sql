-- 自动生成：mock/generator/gen_training.py（请勿手工修改）
SET NAMES utf8mb4;

INSERT IGNORE INTO `course_category` (`id`,`parent_id`,`category_name`,`sort_no`) VALUES
  (1, 0, '技术类', 10),
  (2, 0, '产品类', 20),
  (3, 0, '管理类', 30),
  (4, 0, '销售类', 40),
  (5, 0, '市场类', 50),
  (6, 0, '职能类', 60),
  (7, 0, '数据类', 70),
  (8, 0, '通用类', 80);

INSERT IGNORE INTO `course` (`id`,`category_id`,`course_name`,`course_type`,`skill_ids`,`applicable_pos`,`difficulty`,`duration_hours`,`provider`,`outline`) VALUES
  (1, 1, 'Java实战课', 'ONLINE', '1', NULL, 2, 10.0, '外部机构', '围绕Java的核心方法与实操练习'),
  (2, 1, 'Spring Boot实战课', 'ONLINE', '2', NULL, 3, 14.0, '在线平台', '围绕Spring Boot的核心方法与实操练习'),
  (3, 1, 'MySQL实战课', 'ONLINE', '3', NULL, 1, 18.0, '内部讲师', '围绕MySQL的核心方法与实操练习'),
  (4, 1, 'Redis实战课', 'ONLINE', '4', NULL, 2, 6.0, '外部机构', '围绕Redis的核心方法与实操练习'),
  (5, 1, '微服务架构实战课', 'ONLINE', '5', NULL, 3, 10.0, '在线平台', '围绕微服务架构的核心方法与实操练习'),
  (6, 1, 'Vue3实战课', 'ONLINE', '6', NULL, 1, 14.0, '内部讲师', '围绕Vue3的核心方法与实操练习'),
  (7, 1, 'TypeScript实战课', 'ONLINE', '7', NULL, 2, 18.0, '外部机构', '围绕TypeScript的核心方法与实操练习'),
  (8, 1, 'Python实战课', 'ONLINE', '8', NULL, 3, 6.0, '在线平台', '围绕Python的核心方法与实操练习'),
  (9, 1, '数据分析实战课', 'ONLINE', '9', NULL, 1, 10.0, '内部讲师', '围绕数据分析的核心方法与实操练习'),
  (10, 1, '机器学习实战课', 'ONLINE', '10', NULL, 2, 14.0, '外部机构', '围绕机器学习的核心方法与实操练习'),
  (11, 1, 'Docker实战课', 'ONLINE', '11', NULL, 3, 18.0, '在线平台', '围绕Docker的核心方法与实操练习'),
  (12, 1, 'Kubernetes实战课', 'ONLINE', '12', NULL, 1, 6.0, '内部讲师', '围绕Kubernetes的核心方法与实操练习'),
  (13, 2, '需求分析实战课', 'ONLINE', '13', NULL, 2, 10.0, '外部机构', '围绕需求分析的核心方法与实操练习'),
  (14, 2, '原型设计实战课', 'ONLINE', '14', NULL, 3, 14.0, '在线平台', '围绕原型设计的核心方法与实操练习'),
  (15, 2, '用户研究实战课', 'ONLINE', '15', NULL, 1, 18.0, '内部讲师', '围绕用户研究的核心方法与实操练习'),
  (16, 2, '数据驱动决策实战课', 'ONLINE', '16', NULL, 2, 6.0, '外部机构', '围绕数据驱动决策的核心方法与实操练习'),
  (17, 2, '竞品分析实战课', 'ONLINE', '17', NULL, 3, 10.0, '在线平台', '围绕竞品分析的核心方法与实操练习'),
  (18, 2, '产品规划实战课', 'ONLINE', '18', NULL, 1, 14.0, '内部讲师', '围绕产品规划的核心方法与实操练习'),
  (19, 3, '团队管理实战课', 'ONLINE', '19', NULL, 2, 18.0, '外部机构', '围绕团队管理的核心方法与实操练习'),
  (20, 3, '目标管理实战课', 'ONLINE', '20', NULL, 3, 6.0, '在线平台', '围绕目标管理的核心方法与实操练习'),
  (21, 3, '跨部门协作实战课', 'ONLINE', '21', NULL, 1, 10.0, '内部讲师', '围绕跨部门协作的核心方法与实操练习'),
  (22, 3, '绩效面谈实战课', 'ONLINE', '22', NULL, 2, 14.0, '外部机构', '围绕绩效面谈的核心方法与实操练习'),
  (23, 3, '人才盘点实战课', 'ONLINE', '23', NULL, 3, 18.0, '在线平台', '围绕人才盘点的核心方法与实操练习'),
  (24, 3, '项目管理实战课', 'ONLINE', '24', NULL, 1, 6.0, '内部讲师', '围绕项目管理的核心方法与实操练习'),
  (25, 4, '客户开发实战课', 'ONLINE', '25', NULL, 2, 10.0, '外部机构', '围绕客户开发的核心方法与实操练习'),
  (26, 4, '商务谈判实战课', 'ONLINE', '26', NULL, 3, 14.0, '在线平台', '围绕商务谈判的核心方法与实操练习'),
  (27, 4, '渠道管理实战课', 'ONLINE', '27', NULL, 1, 18.0, '内部讲师', '围绕渠道管理的核心方法与实操练习'),
  (28, 4, '招投标实战课', 'ONLINE', '28', NULL, 2, 6.0, '外部机构', '围绕招投标的核心方法与实操练习'),
  (29, 4, '大客户维护实战课', 'ONLINE', '29', NULL, 3, 10.0, '在线平台', '围绕大客户维护的核心方法与实操练习'),
  (30, 5, '品牌策划实战课', 'ONLINE', '30', NULL, 1, 14.0, '内部讲师', '围绕品牌策划的核心方法与实操练习'),
  (31, 5, '内容运营实战课', 'ONLINE', '31', NULL, 2, 18.0, '外部机构', '围绕内容运营的核心方法与实操练习'),
  (32, 5, '活动执行实战课', 'ONLINE', '32', NULL, 3, 6.0, '在线平台', '围绕活动执行的核心方法与实操练习'),
  (33, 5, '广告投放实战课', 'ONLINE', '33', NULL, 1, 10.0, '内部讲师', '围绕广告投放的核心方法与实操练习'),
  (34, 5, '市场调研实战课', 'ONLINE', '34', NULL, 2, 14.0, '外部机构', '围绕市场调研的核心方法与实操练习'),
  (35, 6, '招聘面试实战课', 'ONLINE', '35', NULL, 3, 18.0, '在线平台', '围绕招聘面试的核心方法与实操练习'),
  (36, 6, '薪酬核算实战课', 'ONLINE', '36', NULL, 1, 6.0, '内部讲师', '围绕薪酬核算的核心方法与实操练习'),
  (37, 6, '劳动关系实战课', 'ONLINE', '37', NULL, 2, 10.0, '外部机构', '围绕劳动关系的核心方法与实操练习'),
  (38, 6, '财务分析实战课', 'ONLINE', '38', NULL, 3, 14.0, '在线平台', '围绕财务分析的核心方法与实操练习'),
  (39, 6, '预算管理实战课', 'ONLINE', '39', NULL, 1, 18.0, '内部讲师', '围绕预算管理的核心方法与实操练习'),
  (40, 6, '法务合规实战课', 'ONLINE', '40', NULL, 2, 6.0, '外部机构', '围绕法务合规的核心方法与实操练习'),
  (41, 7, 'SQL 查询实战课', 'ONLINE', '41', NULL, 3, 10.0, '在线平台', '围绕SQL 查询的核心方法与实操练习'),
  (42, 7, '指标体系设计实战课', 'ONLINE', '42', NULL, 1, 14.0, '内部讲师', '围绕指标体系设计的核心方法与实操练习'),
  (43, 7, '报表可视化实战课', 'ONLINE', '43', NULL, 2, 18.0, '外部机构', '围绕报表可视化的核心方法与实操练习'),
  (44, 7, 'A/B 测试实战课', 'ONLINE', '44', NULL, 3, 6.0, '在线平台', '围绕A/B 测试的核心方法与实操练习'),
  (45, 7, '数据建模实战课', 'ONLINE', '45', NULL, 1, 10.0, '内部讲师', '围绕数据建模的核心方法与实操练习'),
  (46, 8, '沟通表达实战课', 'ONLINE', '46', NULL, 2, 14.0, '外部机构', '围绕沟通表达的核心方法与实操练习'),
  (47, 8, '公文写作实战课', 'ONLINE', '47', NULL, 3, 18.0, '在线平台', '围绕公文写作的核心方法与实操练习'),
  (48, 8, 'Excel 高级应用实战课', 'ONLINE', '48', NULL, 1, 6.0, '内部讲师', '围绕Excel 高级应用的核心方法与实操练习'),
  (49, 8, 'PPT 呈现实战课', 'ONLINE', '49', NULL, 2, 10.0, '外部机构', '围绕PPT 呈现的核心方法与实操练习'),
  (50, 8, '时间管理实战课', 'ONLINE', '50', NULL, 3, 14.0, '在线平台', '围绕时间管理的核心方法与实操练习');

DELETE FROM `training_effect`;
DELETE FROM `learning_task`;
DELETE FROM `learning_path_instance`;
DELETE FROM `learning_path_node`;
DELETE FROM `learning_path_template`;

INSERT INTO `learning_path_template` (`id`,`template_name`,`target_position_id`,`applicable_level`,`total_hours`,`description`,`status`) VALUES
  (1, '研发晋升路径', 3, 'P5-P6', 40.0, '研发序列从高级工程师到技术负责人的能力补齐', 1),
  (2, '管理能力提升', 4, 'M2-M3', 48.0, '新任技术经理的管理基本功', 1),
  (3, '数据分析进阶', 32, 'P5-P7', 30.0, '面向业务的数据分析能力提升', 1);

INSERT INTO `learning_path_node` (`id`,`template_id`,`stage_no`,`stage_name`,`course_id`,`seq_no`,`pre_node_ids`,`required_flag`,`target_skills`) VALUES
  (1, 1, 1, '基础补强', 1, 1, NULL, 1, '1'),
  (2, 1, 1, '基础补强', 3, 2, NULL, 1, '3'),
  (3, 1, 2, '进阶提升', 4, 3, NULL, 1, '4'),
  (4, 1, 2, '进阶提升', 24, 4, NULL, 1, '24'),
  (5, 2, 1, '基础补强', 19, 1, NULL, 1, '19'),
  (6, 2, 1, '基础补强', 46, 2, NULL, 1, '46'),
  (7, 2, 2, '进阶提升', 20, 3, NULL, 1, '20'),
  (8, 2, 2, '进阶提升', 21, 4, NULL, 1, '21'),
  (9, 3, 1, '基础补强', 41, 1, NULL, 1, '41'),
  (10, 3, 2, '进阶提升', 42, 2, NULL, 1, '42'),
  (11, 3, 3, '实战应用', 44, 3, NULL, 1, '44');

-- 演示学习路径：覆盖 status 1 进行中 / 2 已完成 / 3 已终止
-- 先插入 8 条 HR 手工创建的，再补 52 条 AI 自动生成的，总计 60 条覆盖培育组样本
INSERT INTO `learning_path_instance` (`id`,`template_id`,`employee_id`,`dept_id`,`target_position`,`gap_skills`,`start_date`,`end_date`,`progress`,`status`,`generated_by`) VALUES
  (101, 1, 1, (SELECT dept_id FROM employee WHERE id = 1), 3, '微服务架构,项目管理', '2026-08-01', '2026-12-31', 45.0, 1, 'HR'),
  (102, 2, 2, (SELECT dept_id FROM employee WHERE id = 2), 32, '团队管理,跨部门协作', '2026-09-01', '2027-01-31', 30.0, 1, 'HR'),
  (103, 1, 3, (SELECT dept_id FROM employee WHERE id = 3), 3, 'MySQL,项目管理', '2026-03-01', '2026-09-30', 100.0, 2, 'HR'),
  (104, 3, 4, (SELECT dept_id FROM employee WHERE id = 4), 32, '指标体系设计,A/B 测试', '2026-02-01', '2026-08-31', 100.0, 2, 'HR'),
  (105, 2, 5, (SELECT dept_id FROM employee WHERE id = 5), 32, '沟通表达,目标管理', '2026-05-01', '2026-08-31', 60.0, 3, 'HR'),
  (106, 3, 6, (SELECT dept_id FROM employee WHERE id = 6), 32, 'SQL 查询,数据分析', '2026-07-01', '2026-11-30', 20.0, 3, 'HR'),
  (107, 1, 7, (SELECT dept_id FROM employee WHERE id = 7), 3, 'Redis,项目管理', '2026-06-01', '2026-12-31', 70.0, 1, 'HR'),
  (108, 3, 8, (SELECT dept_id FROM employee WHERE id = 8), 32, '数据分析,指标建模', '2026-01-01', '2026-07-31', 100.0, 2, 'HR');

-- 补培育组：12 个部门全覆盖，保证 conversion 增益图表有完整对比
INSERT INTO `learning_path_instance` (`template_id`,`employee_id`,`dept_id`,`start_date`,`end_date`,`progress`,`status`,`generated_by`)
SELECT NULL, e.id, e.dept_id,
  DATE_SUB(CURDATE(), INTERVAL FLOOR(RAND()*180) DAY),
  DATE_ADD(DATE_SUB(CURDATE(), INTERVAL FLOOR(RAND()*180) DAY), INTERVAL FLOOR(RAND()*90+30) DAY),
  FLOOR(RAND()*100),
  FLOOR(RAND()*3),
  'AI'
FROM employee e
WHERE e.status = 1
LIMIT 100;

INSERT INTO `learning_task` (`id`,`instance_id`,`node_id`,`course_id`,`stage_no`,`seq_no`,`task_status`,`score`,`finish_time`,`deleted`,`create_time`,`update_time`) VALUES
  (201, 101, 1, 1, 1, 1, 2, 86.0, '2026-08-01', 0, NOW(), NOW()),
  (202, 101, 2, 3, 1, 2, 1, NULL, NULL, 0, NOW(), NOW()),
  (203, 101, 3, 4, 2, 3, 0, NULL, NULL, 0, NOW(), NOW()),
  (204, 101, 4, 24, 2, 4, 0, NULL, NULL, 0, NOW(), NOW()),
  (205, 102, 5, 19, 1, 1, 2, 86.0, '2026-09-01', 0, NOW(), NOW()),
  (206, 102, 6, 46, 1, 2, 1, NULL, NULL, 0, NOW(), NOW()),
  (207, 102, 7, 20, 2, 3, 0, NULL, NULL, 0, NOW(), NOW()),
  (208, 102, 8, 21, 2, 4, 0, NULL, NULL, 0, NOW(), NOW()),
  (209, 103, 1, 1, 1, 1, 2, 89.0, '2026-09-30', 0, NOW(), NOW()),
  (210, 103, 2, 3, 1, 2, 2, 90.0, '2026-09-30', 0, NOW(), NOW()),
  (211, 103, 3, 4, 2, 3, 2, 91.0, '2026-09-30', 0, NOW(), NOW()),
  (212, 103, 4, 24, 2, 4, 2, 92.0, '2026-09-30', 0, NOW(), NOW()),
  (213, 104, 9, 41, 1, 1, 2, 89.0, '2026-08-31', 0, NOW(), NOW()),
  (214, 104, 10, 42, 2, 2, 2, 90.0, '2026-08-31', 0, NOW(), NOW()),
  (215, 104, 11, 44, 3, 3, 2, 91.0, '2026-08-31', 0, NOW(), NOW()),
  (216, 105, 5, 19, 1, 1, 2, 84.0, '2026-05-01', 0, NOW(), NOW()),
  (217, 105, 6, 46, 1, 2, 0, NULL, NULL, 0, NOW(), NOW()),
  (218, 105, 7, 20, 2, 3, 0, NULL, NULL, 0, NOW(), NOW()),
  (219, 105, 8, 21, 2, 4, 0, NULL, NULL, 0, NOW(), NOW()),
  (220, 106, 9, 41, 1, 1, 2, 84.0, '2026-07-01', 0, NOW(), NOW()),
  (221, 106, 10, 42, 2, 2, 0, NULL, NULL, 0, NOW(), NOW()),
  (222, 106, 11, 44, 3, 3, 0, NULL, NULL, 0, NOW(), NOW()),
  (223, 107, 1, 1, 1, 1, 2, 86.0, '2026-06-01', 0, NOW(), NOW()),
  (224, 107, 2, 3, 1, 2, 1, NULL, NULL, 0, NOW(), NOW()),
  (225, 107, 3, 4, 2, 3, 0, NULL, NULL, 0, NOW(), NOW()),
  (226, 107, 4, 24, 2, 4, 0, NULL, NULL, 0, NOW(), NOW()),
  (227, 108, 9, 41, 1, 1, 2, 89.0, '2026-07-31', 0, NOW(), NOW()),
  (228, 108, 10, 42, 2, 2, 2, 90.0, '2026-07-31', 0, NOW(), NOW()),
  (229, 108, 11, 44, 3, 3, 2, 91.0, '2026-07-31', 0, NOW(), NOW());

INSERT INTO `training_effect` (`id`,`instance_id`,`employee_id`,`dept_id`,`join_rate`,`pass_rate`,`score_before`,`score_after`,`improve_value`,`simulate_flag`) VALUES
  (301, 103, 3, (SELECT dept_id FROM employee WHERE id = 3), 96.00, 91.00, 68.50, 84.20, 15.70, 0),
  (302, 104, 4, (SELECT dept_id FROM employee WHERE id = 4), 92.00, 88.00, 66.80, 82.60, 15.80, 0),
  (303, 108, 8, (SELECT dept_id FROM employee WHERE id = 8), 95.00, 90.00, 70.20, 85.90, 15.70, 0),
  (304, 102, 2, (SELECT dept_id FROM employee WHERE id = 2), 88.00, 82.00, 64.50, 78.30, 13.80, 1);
