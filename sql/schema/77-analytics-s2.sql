-- =============================================================
-- S2 扩展：分析平台二期（看板组件/布局、报表订阅、操作审计，4 表）
-- 只增不改：历史 schema 文件不再修改，本文件可重复执行（IF NOT EXISTS）
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 看板组件 ----------
CREATE TABLE IF NOT EXISTS `dashboard_widget` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `widget_code` VARCHAR(64)  NOT NULL COMMENT '组件编码，如 capital_kpi_headcount',
  `widget_name` VARCHAR(64)  NOT NULL,
  `board_code`  VARCHAR(32)  NOT NULL COMMENT 'capital/flow/succession/training/promotion',
  `widget_type` VARCHAR(16)  NOT NULL DEFAULT 'KPI' COMMENT 'KPI/BAR/LINE/PIE/TABLE',
  `metric_code` VARCHAR(64)  NULL COMMENT '关联指标编码',
  `config_json` VARCHAR(1000) NULL COMMENT '展示配置',
  `sort_no`     INT          NOT NULL DEFAULT 0,
  `enabled`     TINYINT      NOT NULL DEFAULT 1,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_widget_code` (`widget_code`),
  KEY `idx_board_sort` (`board_code`, `sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='看板组件';

-- ---------- 看板布局 ----------
CREATE TABLE IF NOT EXISTS `dashboard_layout` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT       NOT NULL,
  `dept_id`     BIGINT       NULL,
  `board_code`  VARCHAR(32)  NOT NULL,
  `layout_json` VARCHAR(2000) NOT NULL COMMENT '组件顺序与显隐',
  `is_default`  TINYINT      NOT NULL DEFAULT 0,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_board` (`user_id`, `board_code`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='看板个性化布局';

-- ---------- 报表订阅 ----------
CREATE TABLE IF NOT EXISTS `report_schedule` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `schedule_name` VARCHAR(128) NOT NULL,
  `template_id`   BIGINT       NOT NULL COMMENT '关联 report_template.id',
  `dept_id`       BIGINT       NULL COMMENT '订阅部门，空表示全公司',
  `cron_expr`     VARCHAR(64)  NOT NULL COMMENT 'cron 表达式，如 0 8 * * MON',
  `recipients`    VARCHAR(255) NULL COMMENT '接收人，逗号分隔',
  `file_format`   VARCHAR(16)  NOT NULL DEFAULT 'EXCEL',
  `enabled`       TINYINT      NOT NULL DEFAULT 1,
  `last_run_time` DATETIME     NULL,
  `next_run_time` DATETIME     NULL,
  `creator_id`    BIGINT       NULL,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_template` (`template_id`),
  KEY `idx_dept_enabled` (`dept_id`, `enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报表定时订阅';

-- ---------- 操作审计 ----------
CREATE TABLE IF NOT EXISTS `sys_operation_log` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT       NULL,
  `user_name`   VARCHAR(32)  NULL,
  `dept_id`     BIGINT       NULL,
  `module`      VARCHAR(32)  NOT NULL COMMENT 'archive/succession/training/promotion/analytics/system',
  `operation`   VARCHAR(64)  NOT NULL COMMENT 'CREATE/UPDATE/DELETE/RUN/EXPORT',
  `target_type` VARCHAR(64)  NULL,
  `target_id`   BIGINT       NULL,
  `method`      VARCHAR(8)   NULL COMMENT 'HTTP 方法',
  `path`        VARCHAR(255) NULL,
  `params`      VARCHAR(1000) NULL,
  `result`      VARCHAR(16)  NOT NULL DEFAULT 'OK' COMMENT 'OK/FAIL',
  `cost_ms`     INT          NULL,
  `ip`          VARCHAR(64)  NULL,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  KEY `idx_module_time` (`module`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作审计（只增不改）';
