-- =============================================================
-- 基础种子数据：角色、权限、演示账号
-- 手工执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev < sql/seed/00-base.sql
-- 演示账号密码统一为 123456（PBKDF2-SHA256，不改真实数据）
-- =============================================================
SET NAMES utf8mb4;

INSERT IGNORE INTO `sys_role` (`id`, `role_code`, `role_name`, `data_scope`, `remark`) VALUES
  (1, 'ADMIN',        '系统管理员', 1, '全部数据范围'),
  (2, 'DEPT_MANAGER', '部门主管',   2, '仅本部门'),
  (3, 'EMPLOYEE',     '普通员工',   3, '仅本人');

INSERT IGNORE INTO `sys_permission` (`id`, `perm_code`, `perm_name`, `module`, `perm_type`, `sort_no`) VALUES
  (1,  'employee:list',      '员工列表',     'archive',   3, 1),
  (2,  'employee:create',    '新增员工',     'archive',   3, 2),
  (3,  'employee:update',    '编辑员工',     'archive',   3, 3),
  (4,  'employee:delete',    '删除员工',     'archive',   3, 4),
  (5,  'employee:import',    '批量导入',     'archive',   3, 5),
  (6,  'employee:export',    '导出员工',     'archive',   3, 6),
  (7,  'employee:self',      '查看本人档案', 'archive',   3, 7),
  (8,  'skill:list',         '技能查询',     'archive',   3, 8),
  (9,  'skill:manage',       '技能维护',     'archive',   3, 9),
  (10, 'performance:list',   '绩效查询',     'archive',   3, 10),
  (11, 'performance:manage', '绩效维护',     'archive',   3, 11),
  (12, 'potential:list',     '潜力查询',     'archive',   3, 12),
  (13, 'potential:manage',   '潜力评估',     'archive',   3, 13),
  (14, 'position:list',      '岗位查询',     'succession',3, 14),
  (15, 'position:manage',    '岗位维护',     'succession',3, 15),
  (16, 'succession:list',    '继任查询',     'succession',3, 16),
  (17, 'succession:manage',  '继任维护',     'succession',3, 17),
  (18, 'risk:list',          '风险查询',     'succession',3, 18),
  (19, 'churn:list',         '预警查询',     'succession',3, 19),
  (20, 'churn:manage',       '预警处置',     'succession',3, 20),
  (21, 'talentpool:manage',  '人才池测算',   'succession',3, 21),
  (22, 'course:list',        '课程查询',     'training',  3, 22),
  (23, 'course:manage',      '课程维护',     'training',  3, 23),
  (24, 'path:list',          '学习路径查询', 'training',  3, 24),
  (25, 'path:generate',      '生成学习路径', 'training',  3, 25),
  (26, 'path:self',          '查看本人路径', 'training',  3, 26),
  (27, 'effect:simulate',    '培训效果模拟', 'training',  3, 27),
  (28, 'promotion:filter',   '晋升筛选',     'promotion', 3, 28),
  (29, 'promotion:compare',  '候选人对比',   'promotion', 3, 29),
  (30, 'promotion:case',     '案例库',       'promotion', 3, 30),
  (31, 'promotion:simulate', '晋升模拟评估', 'promotion', 3, 31),
  (32, 'dashboard:view',     '仪表盘查看',   'analytics', 3, 32),
  (33, 'forecast:view',      '趋势预测',     'analytics', 3, 33),
  (34, 'report:manage',      '报表管理',     'analytics', 3, 34),
  (35, 'modellog:view',      '模型日志',     'analytics', 3, 35),
  (36, 'system:manage',      '系统管理',     'system',    3, 36),
  (37, 'churn:rule:manage',  '预警规则配置', 'succession',3, 37),
  (38, 'path:manage',        '学习路径模板维护', 'training', 3, 38);

-- 管理员：全部权限
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 1, id FROM `sys_permission`;

-- 部门主管：查询类 + 本部门预警处置 + 晋升对比
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 2, id FROM `sys_permission`
WHERE `perm_code` IN (
  'employee:list','employee:export','performance:list','potential:list','skill:list',
  'position:list','succession:list','risk:list','churn:list','churn:manage','talentpool:manage',
  'course:list','path:list','path:generate','effect:simulate',
  'promotion:filter','promotion:compare','promotion:case','promotion:simulate',
  'dashboard:view','forecast:view'
);

-- 普通员工：员工自助，仅查看本人档案/绩效/技能/潜力/学习路径（数据范围=仅本人）
DELETE FROM `sys_role_permission` WHERE `role_id` = 3;
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 3, id FROM `sys_permission`
WHERE `perm_code` IN ('employee:self','path:self');

-- 演示账号（密码均为 123456）
INSERT IGNORE INTO `sys_user` (`id`, `username`, `password`, `real_name`, `employee_id`, `dept_id`, `data_scope`, `status`) VALUES
  (1, 'admin',   'pbkdf2$10000$N1ss8zO5M4RmZ5OzU8di4A==$U+NK2kOLBQs06DRWB0oJmv51VDr/JIAKNWdCO8hPy3Q=', '系统管理员', NULL, 0, 1, 1),
  (2, 'manager', 'pbkdf2$10000$wzTp8pf/aEbZ6ZLD9ViRnA==$AwMUvdN5Ac6sNOCrcZPTkQAmezsc3NtrDq+Eok8VG6g=', '部门主管',   NULL, 0, 2, 1),
  (3, 'staff',   'pbkdf2$10000$yDd5gFES+n6F0SInoPS25w==$JpahiSDnfE3QSisGVdabK0ABbNz5RQZmQcNb6HPCwBY=', '普通员工',   NULL, 0, 3, 1);

INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`) VALUES (1, 1), (2, 2), (3, 3);
