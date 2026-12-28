-- =============================================================
-- S1-5 ：指标管理 / Agent 工具与审计 / 用户与角色（5 表）
-- 只增不改：不改动 50-analytics.sql 与 10-system-archive.sql 的历史表
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 指标快照 ----------
CREATE TABLE IF NOT EXISTS `metric_snapshot` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT,
  `metric_id`    BIGINT        NOT NULL,
  `metric_code`  VARCHAR(64)   NOT NULL,
  `dept_id`      BIGINT        NOT NULL DEFAULT 0 COMMENT '0=全公司口径',
  `period`       VARCHAR(16)   NOT NULL COMMENT '统计周期，如 2026-10 / 2026-Q4',
  `metric_value` DECIMAL(12,2) NOT NULL DEFAULT 0,
  `calc_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `calc_by`      BIGINT        NULL COMMENT '触发计算的用户',
  `source_desc`  VARCHAR(255)  NULL COMMENT '本次取数说明',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_metric_dept_period` (`metric_id`, `dept_id`, `period`),
  KEY `idx_period` (`period`),
  KEY `idx_code` (`metric_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='指标快照（按周期冻结口径结果）';

-- ---------- 指标血缘 ----------
CREATE TABLE IF NOT EXISTS `metric_lineage` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `metric_id`      BIGINT       NOT NULL,
  `metric_code`    VARCHAR(64)  NOT NULL,
  `seq_no`         INT          NOT NULL DEFAULT 0,
  `source_table`   VARCHAR(64)  NOT NULL COMMENT '来源表名',
  `source_field`   VARCHAR(64)  NULL COMMENT '来源字段',
  `transform_desc` VARCHAR(255) NULL COMMENT '加工逻辑说明',
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_metric` (`metric_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='指标血缘（表-字段-加工链路）';

-- ---------- Agent 工具定义 ----------
CREATE TABLE IF NOT EXISTS `agent_tool_def` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT,
  `tool_name`     VARCHAR(64)   NOT NULL COMMENT '与 Python registry 中的工具名一致',
  `tool_desc`     VARCHAR(500)  NULL,
  `module`        VARCHAR(32)   NOT NULL DEFAULT 'system' COMMENT 'archive/succession/training/promotion/analytics/system',
  `owner_batch`   VARCHAR(64)   NULL COMMENT '归属模块与负责人',
  `params_schema` JSON          NULL COMMENT 'JSON Schema 参数定义',
  `required_perm` VARCHAR(128)  NULL COMMENT '调用所需权限码，多个用逗号分隔',
  `read_only`     TINYINT       NOT NULL DEFAULT 1 COMMENT '1 只读 0 允许写',
  `timeout_sec`   INT           NOT NULL DEFAULT 10,
  `status`        TINYINT       NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
  `deleted`       TINYINT       NOT NULL DEFAULT 0,
  `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tool_name` (`tool_name`),
  KEY `idx_module` (`module`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent 工具定义（前端可查、可配权限）';

-- ---------- Agent 工具角色权限矩阵 ----------
CREATE TABLE IF NOT EXISTS `agent_tool_permission` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `role_id`     BIGINT       NOT NULL,
  `tool_id`     BIGINT       NOT NULL,
  `allowed`     TINYINT      NOT NULL DEFAULT 1,
  `remark`      VARCHAR(255) NULL,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_tool` (`role_id`, `tool_id`),
  KEY `idx_tool` (`tool_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色可调用的 Agent 工具矩阵';

-- ---------- 登录日志 ----------
CREATE TABLE IF NOT EXISTS `sys_login_log` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT       NULL,
  `username`    VARCHAR(32)  NULL,
  `dept_id`     BIGINT       NULL,
  `ip`          VARCHAR(64)  NULL,
  `user_agent`  VARCHAR(255) NULL,
  `success`     TINYINT      NOT NULL DEFAULT 1,
  `fail_reason` VARCHAR(255) NULL,
  `login_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `login_time`),
  KEY `idx_time` (`login_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志（只增不改）';
