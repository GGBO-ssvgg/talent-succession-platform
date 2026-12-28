-- =============================================================
-- S2 扩展：人才数据底座二期（绩效周期 / 人才盘点 / 导入批次 / 标签证书，11 表）
-- 只增不改：历史 schema 文件不再修改，本文件可重复执行（IF NOT EXISTS）
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 绩效周期 ----------
CREATE TABLE IF NOT EXISTS `performance_cycle` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `cycle_code`  VARCHAR(32)  NOT NULL COMMENT '周期编码，如 2026-YEAR',
  `cycle_name`  VARCHAR(64)  NOT NULL,
  `cycle_type`  VARCHAR(16)  NOT NULL DEFAULT 'YEAR' COMMENT 'YEAR/HALF/QUARTER',
  `year`        SMALLINT     NOT NULL,
  `start_date`  DATE         NOT NULL,
  `end_date`    DATE         NOT NULL,
  `status`      TINYINT      NOT NULL DEFAULT 0 COMMENT '0未开始 1目标制定 2评估中 3已校准 4已关闭',
  `goal_count`  INT          NOT NULL DEFAULT 0 COMMENT '周期内目标条数（保存目标时回写）',
  `remark`      VARCHAR(500) NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cycle_code` (`cycle_code`),
  KEY `idx_year_status` (`year`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='绩效周期';

-- ---------- 绩效目标 ----------
CREATE TABLE IF NOT EXISTS `performance_goal` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT,
  `cycle_id`      BIGINT        NOT NULL COMMENT '关联 performance_cycle.id',
  `employee_id`   BIGINT        NOT NULL,
  `dept_id`       BIGINT        NOT NULL COMMENT '数据隔离依据',
  `goal_name`     VARCHAR(200)  NOT NULL,
  `goal_type`     VARCHAR(16)   NOT NULL DEFAULT 'KPI' COMMENT 'KPI/OKR/GS',
  `weight`        DECIMAL(5,2)  NOT NULL DEFAULT 10 COMMENT '权重百分比',
  `target_value`  VARCHAR(100)  NULL COMMENT '目标值描述',
  `unit`          VARCHAR(32)   NULL,
  `self_score`    DECIMAL(5,2)  NULL,
  `leader_score`  DECIMAL(5,2)  NULL,
  `final_score`   DECIMAL(5,2)  NULL,
  `status`        TINYINT       NOT NULL DEFAULT 0 COMMENT '0草稿 1已确认 2自评完成 3已评定',
  `remark`        VARCHAR(500)  NULL,
  `deleted`       TINYINT       NOT NULL DEFAULT 0,
  `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cycle_emp_goal` (`cycle_id`, `employee_id`, `goal_name`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='绩效目标';

-- ---------- 绩效校准 ----------
CREATE TABLE IF NOT EXISTS `performance_calibration` (
  `id`             BIGINT        NOT NULL AUTO_INCREMENT,
  `cycle_id`       BIGINT        NOT NULL,
  `employee_id`    BIGINT        NOT NULL,
  `employee_name`  VARCHAR(32)   NOT NULL,
  `dept_id`        BIGINT        NOT NULL,
  `before_score`   DECIMAL(5,2)  NOT NULL,
  `after_score`    DECIMAL(5,2)  NOT NULL,
  `before_rating`  VARCHAR(8)    NULL,
  `after_rating`   VARCHAR(8)    NULL,
  `adjust_reason`  VARCHAR(500)  NULL,
  `calibrator_id`  BIGINT        NULL,
  `calibrate_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted`        TINYINT       NOT NULL DEFAULT 0,
  `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_cycle` (`cycle_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='绩效校准记录';

-- ---------- 人才盘点批次 ----------
CREATE TABLE IF NOT EXISTS `talent_review` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `review_no`    VARCHAR(32)  NOT NULL COMMENT '盘点编号 PD2026H1',
  `review_name`  VARCHAR(100) NOT NULL,
  `period`       VARCHAR(32)  NOT NULL COMMENT '盘点周期，如 2026H1',
  `scope_desc`   VARCHAR(200) NULL COMMENT '盘点范围说明',
  `start_date`   DATE         NULL,
  `end_date`     DATE         NULL,
  `status`       TINYINT      NOT NULL DEFAULT 0 COMMENT '0草稿 1进行中 2已校准 3已归档',
  `item_count`   INT          NOT NULL DEFAULT 0 COMMENT '盘点人数（计算时回写）',
  `remark`       VARCHAR(500) NULL,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_no` (`review_no`),
  KEY `idx_period_status` (`period`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才盘点批次';

-- ---------- 人才盘点明细（九宫格） ----------
CREATE TABLE IF NOT EXISTS `talent_review_item` (
  `id`                BIGINT        NOT NULL AUTO_INCREMENT,
  `review_id`         BIGINT        NOT NULL,
  `employee_id`       BIGINT        NOT NULL,
  `employee_no`       VARCHAR(32)   NULL,
  `employee_name`     VARCHAR(32)   NOT NULL,
  `dept_id`           BIGINT        NOT NULL COMMENT '数据隔离依据',
  `position_name`     VARCHAR(64)   NULL,
  `performance_score` DECIMAL(5,2)  NOT NULL DEFAULT 0,
  `potential_score`   DECIMAL(5,2)  NOT NULL DEFAULT 0,
  `performance_level` VARCHAR(8)    NOT NULL DEFAULT 'M' COMMENT 'H/M/L',
  `potential_level`   VARCHAR(8)    NOT NULL DEFAULT 'M' COMMENT 'H/M/L',
  `grid_cell`         VARCHAR(8)    NOT NULL DEFAULT 'M-M' COMMENT '九宫格，如 H-H',
  `action_suggestion` VARCHAR(200)  NULL,
  `is_key_talent`     TINYINT       NOT NULL DEFAULT 0,
  `remark`            VARCHAR(500)  NULL,
  `deleted`           TINYINT       NOT NULL DEFAULT 0,
  `create_time`       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_emp` (`review_id`, `employee_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_grid` (`review_id`, `grid_cell`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才盘点明细（九宫格）';

-- ---------- 员工外部工作经历 ----------
CREATE TABLE IF NOT EXISTS `employee_work_history` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`    BIGINT       NOT NULL,
  `dept_id`        BIGINT       NOT NULL,
  `company_name`   VARCHAR(128) NOT NULL,
  `position_name`  VARCHAR(64)  NULL,
  `industry`       VARCHAR(64)  NULL,
  `start_date`     DATE         NULL,
  `end_date`       DATE         NULL,
  `achievement`    VARCHAR(500) NULL,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_emp` (`employee_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工外部工作经历';

-- ---------- 员工证书 ----------
CREATE TABLE IF NOT EXISTS `employee_certificate` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`  BIGINT       NOT NULL,
  `dept_id`      BIGINT       NOT NULL,
  `cert_name`    VARCHAR(128) NOT NULL,
  `cert_type`    VARCHAR(32)  NOT NULL DEFAULT 'PRO' COMMENT 'PRO/LANG/DEGREE/OTHER',
  `cert_no`      VARCHAR(64)  NULL,
  `issue_org`    VARCHAR(128) NULL,
  `issue_date`   DATE         NULL,
  `expire_date`  DATE         NULL,
  `level`        VARCHAR(32)  NULL,
  `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '1有效 2已过期 3待审核',
  `remark`       VARCHAR(255) NULL,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_emp_cert_no` (`employee_id`, `cert_no`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_cert_type` (`cert_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工证书';

-- ---------- 标签定义 ----------
CREATE TABLE IF NOT EXISTS `tag_def` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `tag_code`    VARCHAR(32)  NOT NULL,
  `tag_name`    VARCHAR(64)  NOT NULL,
  `tag_type`    VARCHAR(16)  NOT NULL DEFAULT 'CUSTOM' COMMENT 'SKILL/ABILITY/STATUS/CUSTOM',
  `color`       VARCHAR(16)  NULL COMMENT '展示色，如 #3B82F6',
  `description` VARCHAR(255) NULL,
  `status`      TINYINT      NOT NULL DEFAULT 1,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tag_code` (`tag_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工标签定义';

-- ---------- 员工标签 ----------
CREATE TABLE IF NOT EXISTS `employee_tag` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id` BIGINT       NOT NULL,
  `dept_id`     BIGINT       NOT NULL,
  `tag_id`      BIGINT       NOT NULL,
  `source`      VARCHAR(16)  NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL/RULE',
  `expire_date` DATE         NULL,
  `remark`      VARCHAR(255) NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_emp_tag` (`employee_id`, `tag_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_tag` (`tag_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工标签关联';

-- ---------- 导入批次 ----------
CREATE TABLE IF NOT EXISTS `import_batch` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `batch_no`       VARCHAR(32)  NOT NULL COMMENT '批次号 IMP20261102xxxx',
  `biz_type`       VARCHAR(32)  NOT NULL DEFAULT 'EMPLOYEE' COMMENT 'EMPLOYEE/CERTIFICATE/PERFORMANCE',
  `file_name`      VARCHAR(200) NULL,
  `total_rows`     INT          NOT NULL DEFAULT 0,
  `success_rows`   INT          NOT NULL DEFAULT 0,
  `failed_rows`    INT          NOT NULL DEFAULT 0,
  `status`         TINYINT      NOT NULL DEFAULT 0 COMMENT '0处理中 1全部成功 2部分失败 3失败',
  `operator_id`    BIGINT       NULL,
  `operator_name`  VARCHAR(32)  NULL,
  `error_file`     VARCHAR(255) NULL COMMENT '错误文件路径（预留）',
  `remark`         VARCHAR(500) NULL,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_batch_no` (`batch_no`),
  KEY `idx_biz_status` (`biz_type`, `status`),
  KEY `idx_operator` (`operator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导入批次';

-- ---------- 导入失败行 ----------
CREATE TABLE IF NOT EXISTS `import_batch_row` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `batch_id`      BIGINT       NOT NULL,
  `row_no`        INT          NOT NULL COMMENT 'Excel 行号',
  `employee_no`   VARCHAR(32)  NULL,
  `employee_name` VARCHAR(32)  NULL,
  `field_name`    VARCHAR(64)  NULL COMMENT '出错字段',
  `error_msg`     VARCHAR(500) NOT NULL,
  `raw_data`      VARCHAR(500) NULL COMMENT '原始行摘要',
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_batch_row` (`batch_id`, `row_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导入失败行明细';
