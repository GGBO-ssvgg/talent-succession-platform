-- =============================================================
-- 数据底座：系统公共 + 员工档案（18 表）
-- 约定：utf8mb4 / InnoDB / 逻辑删除 deleted / 自动时间戳
-- 数据权限：业务表带 dept_id（见 Docs/00-总览/权限设计.md）
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 组织 ----------
CREATE TABLE IF NOT EXISTS `department` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `parent_id`   BIGINT       NOT NULL DEFAULT 0 COMMENT '上级部门，0 为根',
  `dept_code`   VARCHAR(32)  NOT NULL COMMENT '部门编码',
  `dept_name`   VARCHAR(64)  NOT NULL COMMENT '部门名称',
  `leader_id`   BIGINT       NULL COMMENT '负责人员工ID',
  `sort_no`     INT          NOT NULL DEFAULT 0,
  `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dept_code` (`dept_code`),
  KEY `idx_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门';

CREATE TABLE IF NOT EXISTS `position` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `position_code`  VARCHAR(32)  NOT NULL COMMENT '岗位编码',
  `position_name`  VARCHAR(64)  NOT NULL COMMENT '岗位名称',
  `dept_id`        BIGINT       NOT NULL COMMENT '归属部门',
  `position_level` VARCHAR(16)  NOT NULL DEFAULT 'P1' COMMENT '层级 P1~P9 / M1~M4',
  `is_key`         TINYINT      NOT NULL DEFAULT 0 COMMENT '是否关键岗位 1是',
  `headcount`      INT          NOT NULL DEFAULT 1 COMMENT '编制人数',
  `description`    VARCHAR(500) NULL COMMENT '岗位职责',
  `status`         TINYINT      NOT NULL DEFAULT 1,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_position_code` (`position_code`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_key` (`is_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='岗位';

-- ---------- 员工 ----------
CREATE TABLE IF NOT EXISTS `employee` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_no` VARCHAR(32)  NOT NULL COMMENT '工号',
  `name`        VARCHAR(32)  NOT NULL COMMENT '姓名',
  `gender`      TINYINT      NOT NULL DEFAULT 0 COMMENT '0未知 1男 2女',
  `birth_date`  DATE         NULL,
  `dept_id`     BIGINT       NOT NULL COMMENT '所属部门（数据隔离依据）',
  `position_id` BIGINT       NOT NULL COMMENT '当前岗位',
  `hire_date`   DATE         NOT NULL COMMENT '入职日期',
  `leave_date`  DATE         NULL COMMENT '离职日期（status=3 时填写，用于流失趋势）',
  `education`   VARCHAR(16)  NULL COMMENT '专科/本科/硕士/博士',
  `work_years`  DECIMAL(4,1) NOT NULL DEFAULT 0 COMMENT '工龄（年）',
  `phone`       VARCHAR(20)  NULL,
  `email`       VARCHAR(64)  NULL,
  `status`      TINYINT      NOT NULL DEFAULT 2 COMMENT '1在职 2试用 3离职',
  `remark`      VARCHAR(255) NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_employee_no` (`employee_no`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_position` (`position_id`),
  KEY `idx_status` (`status`),
  KEY `idx_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工档案';

-- ---------- 技能体系 ----------
CREATE TABLE IF NOT EXISTS `skill_category` (
  `id`            BIGINT      NOT NULL AUTO_INCREMENT,
  `parent_id`     BIGINT      NOT NULL DEFAULT 0,
  `category_name` VARCHAR(64) NOT NULL,
  `sort_no`       INT         NOT NULL DEFAULT 0,
  `deleted`       TINYINT     NOT NULL DEFAULT 0,
  `create_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='技能分类';

CREATE TABLE IF NOT EXISTS `skill` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT       NOT NULL,
  `skill_name`  VARCHAR(64)  NOT NULL,
  `skill_desc`  VARCHAR(255) NULL,
  `is_core`     TINYINT      NOT NULL DEFAULT 0 COMMENT '是否核心技能',
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_skill_name` (`skill_name`),
  KEY `idx_category` (`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='技能字典（全公司共享）';

CREATE TABLE IF NOT EXISTS `employee_skill` (
  `id`             BIGINT   NOT NULL AUTO_INCREMENT,
  `employee_id`    BIGINT   NOT NULL,
  `dept_id`        BIGINT   NOT NULL COMMENT '冗余部门，用于行级隔离',
  `skill_id`       BIGINT   NOT NULL,
  `skill_level`    TINYINT  NOT NULL DEFAULT 1 COMMENT '1~5 级',
  `mastery_months` INT      NOT NULL DEFAULT 0 COMMENT '掌握时长（月）',
  `cert_flag`      TINYINT  NOT NULL DEFAULT 0 COMMENT '是否有认证',
  `last_use_date`  DATE     NULL,
  `deleted`        TINYINT  NOT NULL DEFAULT 0,
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_emp_skill` (`employee_id`, `skill_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_skill` (`skill_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工技能档案';

-- ---------- 绩效 ----------
CREATE TABLE IF NOT EXISTS `performance_dimension` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `dim_code`    VARCHAR(32)  NOT NULL COMMENT '维度编码',
  `dim_name`    VARCHAR(64)  NOT NULL COMMENT '维度名称',
  `weight`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '权重（%）',
  `sort_no`     INT          NOT NULL DEFAULT 0,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dim_code` (`dim_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='绩效考核维度字典';

CREATE TABLE IF NOT EXISTS `performance_record` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`    BIGINT       NOT NULL,
  `dept_id`        BIGINT       NOT NULL,
  `perf_year`      SMALLINT     NOT NULL COMMENT '绩效年份',
  `perf_period`    VARCHAR(8)   NOT NULL DEFAULT 'YEAR' COMMENT 'YEAR/H1/H2/Q1~Q4',
  `score`          DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '总分',
  `rating`         VARCHAR(8)   NULL COMMENT 'S/A/B/C/D',
  `rank_in_dept`   INT          NULL COMMENT '部门内排名',
  `comment`        VARCHAR(500) NULL,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_emp_year_period` (`employee_id`, `perf_year`, `perf_period`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_year` (`perf_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='历年绩效记录';

CREATE TABLE IF NOT EXISTS `performance_dim_record` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `record_id`    BIGINT       NOT NULL COMMENT 'performance_record.id',
  `dimension_id` BIGINT       NOT NULL,
  `score`        DECIMAL(5,2) NOT NULL DEFAULT 0,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_record_dim` (`record_id`, `dimension_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='绩效各维度得分';

-- ---------- 潜力 ----------
CREATE TABLE IF NOT EXISTS `potential_indicator` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `indicator_code` VARCHAR(32)  NOT NULL COMMENT '指标编码',
  `indicator_name` VARCHAR(64)  NOT NULL COMMENT '指标名称',
  `weight`         DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '权重（%）',
  `max_score`      DECIMAL(5,2) NOT NULL DEFAULT 100,
  `sort_no`        INT          NOT NULL DEFAULT 0,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_indicator_code` (`indicator_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='潜力评估指标字典';

CREATE TABLE IF NOT EXISTS `potential_assessment` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`      BIGINT       NOT NULL,
  `dept_id`          BIGINT       NOT NULL,
  `assess_year`      SMALLINT     NOT NULL,
  `indicator_values` JSON         NULL COMMENT '各指标原始值 {code: value}',
  `total_score`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '潜力综合得分 0~100',
  `level`            VARCHAR(8)   NULL COMMENT '高潜/中潜/一般',
  `model_version`    VARCHAR(16)  NOT NULL DEFAULT 'v1' COMMENT '评分模型版本',
  `assessor_id`      BIGINT       NULL COMMENT '评估人（HR）',
  `deleted`          TINYINT      NOT NULL DEFAULT 0,
  `create_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_emp_assess_year` (`employee_id`, `assess_year`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='潜力评估记录';

-- ---------- 系统 ----------
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `username`        VARCHAR(32)  NOT NULL,
  `password`        VARCHAR(128) NOT NULL COMMENT 'PBKDF2 摘要，格式 pbkdf2$轮数$salt$hash',
  `real_name`       VARCHAR(32)  NOT NULL,
  `employee_id`     BIGINT       NULL COMMENT '关联员工（仅本人范围用）',
  `dept_id`         BIGINT       NOT NULL DEFAULT 0,
  `data_scope`      TINYINT      NOT NULL DEFAULT 3 COMMENT '1全部 2本部门 3仅本人',
  `status`          TINYINT      NOT NULL DEFAULT 1,
  `last_login_time` DATETIME     NULL,
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户';

CREATE TABLE IF NOT EXISTS `sys_role` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `role_code`   VARCHAR(32)  NOT NULL COMMENT 'ADMIN/DEPT_MANAGER/EMPLOYEE',
  `role_name`   VARCHAR(64)  NOT NULL,
  `data_scope`  TINYINT      NOT NULL DEFAULT 3 COMMENT '角色默认数据范围',
  `remark`      VARCHAR(255) NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色';

CREATE TABLE IF NOT EXISTS `sys_user_role` (
  `id`          BIGINT   NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT   NOT NULL,
  `role_id`     BIGINT   NOT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`, `role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联';

CREATE TABLE IF NOT EXISTS `sys_permission` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `perm_code`   VARCHAR(64) NOT NULL COMMENT '如 employee:list',
  `perm_name`   VARCHAR(64) NOT NULL,
  `module`      VARCHAR(32) NOT NULL COMMENT 'archive/succession/training/promotion/analytics/system',
  `perm_type`   TINYINT     NOT NULL DEFAULT 3 COMMENT '1菜单 2按钮 3接口',
  `parent_id`   BIGINT      NOT NULL DEFAULT 0,
  `sort_no`     INT         NOT NULL DEFAULT 0,
  `deleted`     TINYINT     NOT NULL DEFAULT 0,
  `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_perm_code` (`perm_code`),
  KEY `idx_module` (`module`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限点';

CREATE TABLE IF NOT EXISTS `sys_role_permission` (
  `id`            BIGINT   NOT NULL AUTO_INCREMENT,
  `role_id`       BIGINT   NOT NULL,
  `permission_id` BIGINT   NOT NULL,
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`, `permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色权限关联';

CREATE TABLE IF NOT EXISTS `sys_audit_log` (
  `id`          BIGINT        NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT        NULL,
  `username`    VARCHAR(32)   NULL,
  `dept_id`     BIGINT        NULL,
  `module`      VARCHAR(32)   NULL,
  `action`      VARCHAR(64)   NULL COMMENT '操作类型',
  `target_type` VARCHAR(32)   NULL,
  `target_id`   BIGINT        NULL,
  `cross_dept`  TINYINT       NOT NULL DEFAULT 0 COMMENT '1 表示跨部门放行',
  `detail`      VARCHAR(1000) NULL,
  `ip`          VARCHAR(64)   NULL,
  `cost_ms`     INT           NULL,
  `create_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  KEY `idx_cross` (`cross_dept`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作审计日志（只增不改）';

CREATE TABLE IF NOT EXISTS `sys_file` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `biz_type`     VARCHAR(32)  NOT NULL COMMENT 'employee_import/report/case 等',
  `biz_id`       BIGINT       NULL,
  `file_name`    VARCHAR(255) NOT NULL,
  `file_path`    VARCHAR(500) NOT NULL COMMENT 'MinIO 或本地相对路径',
  `file_size`    BIGINT       NOT NULL DEFAULT 0,
  `content_type` VARCHAR(64)  NULL,
  `uploader_id`  BIGINT       NULL,
  `dept_id`      BIGINT       NULL,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_biz` (`biz_type`, `biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文件记录';
