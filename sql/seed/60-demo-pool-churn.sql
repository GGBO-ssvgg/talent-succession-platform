-- 自动生成：mock/generator/gen_pool_churn.py（种子 2031，请勿手工修改）
SET NAMES utf8mb4;

DELETE FROM `talent_pool_calc`;
DELETE FROM `talent_pool_config`;
DELETE FROM `churn_warning_log`;
DELETE FROM `churn_warning`;
DELETE FROM `churn_rule`;

INSERT INTO `talent_pool_config` (`id`,`dept_id`,`position_level`,`turnover_rate`,`growth_rate`,`reserve_ratio`,`min_capacity`) VALUES
  (1, 1, 'P', 11.6, 8.6, 2, 1),
  (2, 1, 'M', 12.7, 16.3, 1, 1),
  (3, 2, 'P', 9.4, 12.8, 2, 1),
  (4, 2, 'M', 7.2, 7.8, 1, 1),
  (5, 3, 'P', 5.7, 5.9, 2, 1),
  (6, 3, 'M', 11.7, 4.0, 1, 1),
  (7, 4, 'P', 7.0, 9.3, 2, 1),
  (8, 4, 'M', 9.2, 6.9, 1, 1),
  (9, 5, 'P', 15.0, 15.4, 2, 1),
  (10, 5, 'M', 13.7, 6.7, 1, 1),
  (11, 6, 'P', 6.7, 18.5, 2, 1),
  (12, 6, 'M', 8.7, 9.5, 1, 1),
  (13, 7, 'P', 14.6, 4.5, 2, 1),
  (14, 7, 'M', 5.2, 16.0, 1, 1),
  (15, 8, 'P', 10.8, 20.0, 2, 1),
  (16, 8, 'M', 10.9, 12.4, 1, 1),
  (17, 9, 'P', 8.8, 16.2, 2, 1),
  (18, 9, 'M', 10.0, 12.8, 1, 1),
  (19, 10, 'P', 13.8, 16.0, 2, 1),
  (20, 10, 'M', 5.4, 8.2, 1, 1),
  (21, 11, 'P', 10.9, 8.1, 2, 1),
  (22, 11, 'M', 14.6, 17.8, 1, 1),
  (23, 12, 'P', 7.1, 11.0, 2, 1),
  (24, 12, 'M', 13.4, 4.4, 1, 1);

INSERT INTO `churn_rule` (`id`,`rule_name`,`rule_condition`,`risk_score`,`warning_level`,`enabled`,`notify_to`) VALUES
  (1, '绩效持续下滑的老员工', '[{"field":"workYears","op":">=","value":"5"},{"field":"perfTrend","op":"<=","value":"-3"}]', 30, 3, 1, 'DEPT_MANAGER'),
  (2, '潜力明显偏低', '[{"field":"potentialScore","op":"<","value":"65"}]', 25, 1, 1, 'DEPT_MANAGER'),
  (3, '近期绩效不达标', '[{"field":"perfLatest","op":"<","value":"70"}]', 25, 2, 1, 'DEPT_MANAGER'),
  (4, '技能面过窄', '[{"field":"skillCount","op":"<","value":"4"}]', 20, 1, 1, 'HR');

-- 演示预警：覆盖 level 1/2/3 与 handle_status 0/1/2/3
INSERT INTO `churn_warning` (`id`,`employee_id`,`dept_id`,`risk_score`,`warning_level`,`trigger_rules`,`trigger_desc`,`warning_time`,`handle_status`,`handler_id`,`handle_time`) VALUES
  (9001, 3, (SELECT dept_id FROM employee WHERE id = 3), 45.0, 1, '[潜力明显偏低, 技能面过窄]', '命中规则：潜力明显偏低、技能面过窄；潜力 62 分低于阈值 65；技能仅 3 项低于阈值 4', NOW() - INTERVAL 3 DAY, 0, NULL, NULL),
  (9002, 27, (SELECT dept_id FROM employee WHERE id = 27), 50.0, 2, '[近期绩效不达标, 技能面过窄]', '命中规则：近期绩效不达标、技能面过窄；最近绩效 66 分低于 70；技能仅 3 项', NOW() - INTERVAL 4 DAY, 0, NULL, NULL),
  (9003, 58, (SELECT dept_id FROM employee WHERE id = 58), 80.0, 3, '[绩效持续下滑的老员工, 近期绩效不达标, 潜力明显偏低]', '命中规则：绩效持续下滑的老员工、近期绩效不达标、潜力明显偏低；工龄 8 年绩效连续两年下滑；最近绩效 58；潜力 60', NOW() - INTERVAL 2 DAY, 0, NULL, NULL),
  (9004, 91, (SELECT dept_id FROM employee WHERE id = 91), 45.0, 2, '[近期绩效不达标, 潜力明显偏低]', '命中规则：近期绩效不达标、潜力明显偏低；最近绩效 68 分；潜力 63 分', NOW() - INTERVAL 5 DAY, 0, NULL, NULL),
  (9005, 120, (SELECT dept_id FROM employee WHERE id = 120), 45.0, 1, '[潜力明显偏低, 技能面过窄]', '命中规则：潜力明显偏低、技能面过窄；潜力 61 分；技能 3 项', NOW() - INTERVAL 6 DAY, 1, 1, NOW() - INTERVAL 5 DAY),
  (9006, 155, (SELECT dept_id FROM employee WHERE id = 155), 50.0, 2, '[近期绩效不达标, 技能面过窄]', '命中规则：近期绩效不达标、技能面过窄；最近绩效 65 分；技能 3 项', NOW() - INTERVAL 7 DAY, 1, 1, NOW() - INTERVAL 6 DAY),
  (9007, 188, (SELECT dept_id FROM employee WHERE id = 188), 85.0, 3, '[绩效持续下滑的老员工, 近期绩效不达标, 潜力明显偏低]', '命中规则：绩效持续下滑的老员工、近期绩效不达标、潜力明显偏低；工龄 9 年绩效下滑 12 分；潜力 58 分', NOW() - INTERVAL 8 DAY, 1, 1, NOW() - INTERVAL 7 DAY),
  (9008, 219, (SELECT dept_id FROM employee WHERE id = 219), 75.0, 3, '[绩效持续下滑的老员工, 技能面过窄]', '命中规则：绩效持续下滑的老员工、技能面过窄；工龄 6 年绩效下滑 5 分；技能 3 项', NOW() - INTERVAL 9 DAY, 1, 1, NOW() - INTERVAL 8 DAY),
  (9009, 260, (SELECT dept_id FROM employee WHERE id = 260), 50.0, 2, '[近期绩效不达标, 潜力明显偏低]', '命中规则：近期绩效不达标、潜力明显偏低；最近绩效 67 分；潜力 64 分', NOW() - INTERVAL 20 DAY, 2, 1, NOW() - INTERVAL 19 DAY),
  (9010, 291, (SELECT dept_id FROM employee WHERE id = 291), 45.0, 1, '[潜力明显偏低, 技能面过窄]', '命中规则：潜力明显偏低、技能面过窄；潜力 60 分；技能 3 项', NOW() - INTERVAL 18 DAY, 2, 1, NOW() - INTERVAL 17 DAY),
  (9011, 322, (SELECT dept_id FROM employee WHERE id = 322), 80.0, 3, '[绩效持续下滑的老员工, 近期绩效不达标]', '命中规则：绩效持续下滑的老员工、近期绩效不达标；工龄 7 年绩效下滑 9 分；最近绩效 62 分', NOW() - INTERVAL 25 DAY, 2, 1, NOW() - INTERVAL 24 DAY),
  (9012, 353, (SELECT dept_id FROM employee WHERE id = 353), 45.0, 2, '[近期绩效不达标, 技能面过窄]', '命中规则：近期绩效不达标、技能面过窄；最近绩效 69 分；技能 3 项', NOW() - INTERVAL 15 DAY, 2, 1, NOW() - INTERVAL 14 DAY),
  (9013, 384, (SELECT dept_id FROM employee WHERE id = 384), 45.0, 1, '[潜力明显偏低, 技能面过窄]', '命中规则：潜力明显偏低、技能面过窄；潜力 64 分；技能 3 项（经核实为评估口径偏差）', NOW() - INTERVAL 30 DAY, 3, 1, NOW() - INTERVAL 29 DAY),
  (9014, 415, (SELECT dept_id FROM employee WHERE id = 415), 45.0, 2, '[近期绩效不达标, 技能面过窄]', '命中规则：近期绩效不达标、技能面过窄；最近绩效 69 分；技能 3 项（经核实部门填报错误）', NOW() - INTERVAL 28 DAY, 3, 1, NOW() - INTERVAL 27 DAY),
  (9015, 446, (SELECT dept_id FROM employee WHERE id = 446), 75.0, 3, '[绩效持续下滑的老员工, 近期绩效不达标]', '命中规则：绩效持续下滑的老员工、近期绩效不达标；工龄 6 年绩效下滑 6 分；经核实为转岗过渡期', NOW() - INTERVAL 22 DAY, 3, 1, NOW() - INTERVAL 21 DAY),
  (9016, 477, (SELECT dept_id FROM employee WHERE id = 477), 45.0, 1, '[潜力明显偏低, 技能面过窄]', '命中规则：潜力明显偏低、技能面过窄；潜力 63 分；技能 3 项（经核实技能台账未更新）', NOW() - INTERVAL 12 DAY, 3, 1, NOW() - INTERVAL 11 DAY),
  (9800, 101, (SELECT dept_id FROM employee WHERE id = 101), 50.0, 2, '[近期绩效不达标, 技能面过窄]', '命中规则：近期绩效不达标、技能面过窄；总经办综合岗，最近绩效 68 分；技能 3 项', NOW() - INTERVAL 16 DAY, 2, 1, NOW() - INTERVAL 15 DAY);

INSERT INTO `churn_warning_log` (`id`,`warning_id`,`action`,`remark`,`operator_id`,`create_time`) VALUES
  (9101, 9005, '跟进中', '已安排部门经理面谈，制定保留方案', 1, NOW() - INTERVAL 5 DAY),
  (9102, 9006, '跟进中', '拟调整岗位职责，观察 1 个月', 1, NOW() - INTERVAL 6 DAY),
  (9103, 9007, '跟进中', '已上报 HRBP，启动保留谈判', 1, NOW() - INTERVAL 7 DAY),
  (9104, 9008, '跟进中', '安排导师辅导，两周后复核', 1, NOW() - INTERVAL 8 DAY),
  (9201, 9009, '跟进中', '沟通薪酬调整方案', 1, NOW() - INTERVAL 16 DAY),
  (9202, 9009, '已解除', '薪酬调整落地，员工确认留任', 1, NOW() - INTERVAL 3 DAY),
  (9203, 9010, '已解除', '轮岗后绩效与潜力回升', 1, NOW() - INTERVAL 4 DAY),
  (9204, 9011, '跟进中', '安排管理培训', 1, NOW() - INTERVAL 20 DAY),
  (9205, 9011, '已解除', '培训后状态改善，风险解除', 1, NOW() - INTERVAL 5 DAY),
  (9206, 9012, '已解除', '部门绩效目标调整后复核通过', 1, NOW() - INTERVAL 6 DAY),
  (9301, 9013, '误报', '评估口径偏差，实际潜力为 78 分', 1, NOW() - INTERVAL 21 DAY),
  (9302, 9014, '误报', '部门绩效填报错误，实际为 76 分', 1, NOW() - INTERVAL 19 DAY),
  (9303, 9015, '误报', '转岗过渡期，不构成流失风险', 1, NOW() - INTERVAL 15 DAY),
  (9304, 9016, '误报', '技能台账滞后，实际技能 5 项', 1, NOW() - INTERVAL 9 DAY),
  (9801, 9800, '跟进中', '安排总经办内部轮岗', 1, NOW() - INTERVAL 15 DAY),
  (9802, 9800, '已解除', '轮岗后绩效回升，风险解除', 1, NOW() - INTERVAL 4 DAY);
