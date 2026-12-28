-- 自动生成：mock/generator/gen_analytics.py（请勿手工修改）
SET NAMES utf8mb4;

DELETE FROM `metric_def`;
DELETE FROM `ai_model_log`;
DELETE FROM `report_template`;

INSERT INTO `metric_def` (`id`,`metric_code`,`metric_name`,`metric_group`,`unit`,`formula_desc`,`source_tables`,`scope_type`,`sort_no`,`enabled`) VALUES
  (1, 'churn_rate', '人才流失率', 'talent_flow', '%', '离职人数 / 全部员工数', 'employee', 2, 1, 1),
  (2, 'hire_rate', '入职率', 'talent_flow', '%', '近一年入职人数 / 在职人数', 'employee', 2, 2, 1),
  (3, 'team_integrity', '梯队完整度', 'team_health', '%', '有候选池的关键岗位 / 关键岗位总数', 'key_position,succession_candidate', 2, 3, 1),
  (4, 'reserve_adequacy', '储备充足率', 'team_health', '%', '一年内可接班人数达标的关键岗位 / 关键岗位总数', 'key_position,succession_candidate', 2, 4, 1),
  (5, 'high_risk_ratio', '岗位风险占比', 'team_health', '%', '高危关键岗位 / 关键岗位总数', 'key_position,position_risk', 2, 5, 1),
  (6, 'promotion_rate', '晋升率', 'promotion', '%', '当年晋升人数 / 在职人数', 'promotion_case,employee', 2, 6, 1),
  (7, 'avg_perf', '平均绩效', 'performance', '分', '最近年度绩效均值', 'performance_record', 2, 7, 1),
  (8, 'avg_potential', '平均潜力', 'performance', '分', '最新潜力评估均值', 'potential_assessment', 2, 8, 1);

INSERT INTO `ai_model_log` (`id`,`model_code`,`model_name`,`train_type`,`train_params`,`accuracy`,`dataset_size`,`version`,`train_time`,`operator`,`remark`) VALUES
  (1, 'potential', '潜力评分模型', 'TRAIN', '{"weights":"entropy","indicators":6}', 0.72, 500, 'v1', NOW(), 'system', '潜力总分与 HR 评级相关系数 0.72'),
  (2, 'churn', '流失预警模型', 'EVAL', '{"algorithm":"rules+heuristic","threshold":40}', 0.81, 458, 'v1', NOW(), 'system', '规则版，AUC 待补离线模型'),
  (3, 'match', '岗位匹配模型', 'TRAIN', '{"method":"coverage","weights":{"skill":0.4,"perf":0.3,"potential":0.3}}', 0.68, 500, 'v1', NOW(), 'system', '候选排序与专家 Top5 重合 3/5'),
  (4, 'potential', '潜力评分模型', 'RETRAIN', '{"weights":"entropy","indicators":6,"seed":2029}', 0.74, 500, 'v2', NOW(), 'system', '补充技能广度指标后重训');

INSERT INTO `report_template` (`id`,`template_name`,`biz_module`,`description`,`config_json`,`status`) VALUES
  (1, '部门人才盘点', 'analytics', '按部门统计人数、平均绩效、潜力与预警数量', '{"chart":"table"}', 1),
  (2, '梯队健康度月报', 'analytics', '关键岗位完整性、储备充足率与风险分布', '{"chart":"bar,pie"}', 1);
