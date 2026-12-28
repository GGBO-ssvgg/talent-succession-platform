-- =============================================================
-- S1 扩展权限码（可重复执行）
-- 执行：docker exec -i tp-mysql mysql -uroot -p123456 tp_dev < sql/seed/01-perm-ext.sql
-- 约定：id 39 起，避免与 00-base.sql 的 1~38 冲突；INSERT IGNORE 保证幂等
-- =============================================================
SET NAMES utf8mb4;

INSERT IGNORE INTO `sys_permission` (`id`, `perm_code`, `perm_name`, `module`, `perm_type`, `sort_no`) VALUES
  -- 组织岗位（4）
  (39, 'org:list',                  '组织架构查看',     'archive',    3, 39),
  (40, 'org:manage',                '组织架构维护',     'archive',    3, 40),
  (41, 'position:frame:list',       '职位族职级查看',   'archive',    3, 41),
  (42, 'position:frame:manage',     '职位族职级维护',   'archive',    3, 42),
  -- 档案扩展（9）
  (43, 'movement:list',             '异动查询',         'archive',    3, 43),
  (44, 'movement:manage',           '异动办理',         'archive',    3, 44),
  (45, 'talentreview:list',         '人才盘点查看',     'archive',    3, 45),
  (46, 'talentreview:manage',       '人才盘点管理',     'archive',    3, 46),
  (47, 'quality:list',              '数据质量查看',     'archive',    3, 47),
  (48, 'quality:manage',            '数据质量修复',     'archive',    3, 48),
  (49, 'import:batch:list',         '导入批次查看',     'archive',    3, 49),
  (50, 'dict:manage',               '数据字典维护',     'archive',    3, 50),
  (51, 'performance:cycle:manage',  '绩效周期管理',     'archive',    3, 51),
  -- 梯队风险（7）
  (52, 'competency:list',           '胜任力模型查看',   'succession', 3, 52),
  (53, 'competency:manage',         '胜任力模型维护',   'succession', 3, 53),
  (54, 'succession:plan:list',      '继任计划查看',     'succession', 3, 54),
  (55, 'succession:plan:manage',    '继任计划管理',     'succession', 3, 55),
  (56, 'pool:list',                 '人才池查看',       'succession', 3, 56),
  (57, 'pool:manage',               '人才池管理',       'succession', 3, 57),
  (58, 'churn:intervention:manage', '留人干预管理',     'succession', 3, 58),
  -- 培育晋升（12）
  (59, 'training:need:list',        '培训需求查看',     'training',   3, 59),
  (60, 'training:need:manage',      '培训需求管理',     'training',   3, 60),
  (61, 'training:program:list',     '培训项目查看',     'training',   3, 61),
  (62, 'training:program:manage',   '培训项目管理',     'training',   3, 62),
  (63, 'effect:view',               '培训效果查看',     'training',   3, 63),
  (64, 'cert:list',                 '认证学分查看',     'training',   3, 64),
  (65, 'cert:manage',               '认证学分管理',     'training',   3, 65),
  (66, 'mentor:list',               '导师带教查看',     'training',   3, 66),
  (67, 'mentor:manage',             '导师带教管理',     'training',   3, 67),
  (68, 'promotion:review:list',     '晋升评审查看',     'promotion',  3, 68),
  (69, 'promotion:review:manage',   '晋升评审管理',     'promotion',  3, 69),
  (70, 'promotion:flow:manage',     '晋升流程办理',     'promotion',  3, 70),
  -- 分析智能（9）
  (71, 'capital:view',              '人力资本看板',     'analytics',  3, 71),
  (72, 'flow:view',                 '人才流动分析',     'analytics',  3, 72),
  (73, 'succession:view',           '梯队健康度',       'analytics',  3, 73),
  (74, 'training:view',             '培训效能分析',     'analytics',  3, 74),
  (75, 'promotion:view',            '晋升效能分析',     'analytics',  3, 75),
  (76, 'metric:list',               '指标管理查看',     'analytics',  3, 76),
  (77, 'metric:manage',             '指标管理维护',     'analytics',  3, 77),
  (78, 'screen:view',               '数据大屏',         'analytics',  3, 78),
  (79, 'report:schedule',           '报表定时订阅',     'analytics',  3, 79),
  -- Agent（5）
  (80, 'agent:workbench',           'Agent 工作台',     'system',     3, 80),
  (81, 'agent:tool:list',           'Agent 工具查看',   'system',     3, 81),
  (82, 'agent:audit:view',          'Agent 调用审计',   'system',     3, 82),
  (83, 'agent:model:manage',        '模型配置管理',     'system',     3, 83),
  (84, 'agent:report:generate',     '智能报告生成',     'system',     3, 84),
  -- 平台（6）
  (85, 'system:user:list',          '用户查看',         'system',     3, 85),
  (86, 'system:user:manage',        '用户维护',         'system',     3, 86),
  (87, 'system:role:manage',        '角色权限维护',     'system',     3, 87),
  (88, 'system:audit:view',         '操作审计查看',     'system',     3, 88),
  (89, 'system:monitor:view',       '系统监控查看',     'system',     3, 89),
  (90, 'system:config:manage',      '系统配置管理',     'system',     3, 90),
  (91, 'agent:tool:manage',         'Agent 工具维护',   'system',     3, 91);

-- 管理员：全部新增权限
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 1, `id` FROM `sys_permission` WHERE `id` BETWEEN 39 AND 91;

-- 部门主管：本部门业务读写 + 分析 + Agent，平台管理一律不给
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 2, `id` FROM `sys_permission`
WHERE `perm_code` IN (
  'org:list','position:frame:list',
  'movement:list','movement:manage','talentreview:list','quality:list','import:batch:list',
  'competency:list','succession:plan:list','pool:list','churn:intervention:manage',
  'training:need:list','training:need:manage','training:program:list','effect:view',
  'cert:list','mentor:list','promotion:review:list','promotion:review:manage','promotion:flow:manage',
  'capital:view','flow:view','succession:view','training:view','promotion:view','report:schedule',
  'agent:workbench'
);

-- 普通员工：保持自助口径，不新增后台页面权限
-- （本人档案/路径已由 00-base.sql 的 employee:self、path:self 控制）
