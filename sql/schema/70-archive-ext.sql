-- =============================================================
-- S1 扩展：人才数据底座（组织/职级/异动/数据质量/字典，11 表）
-- 只增不改：历史 schema 文件不再修改，本文件可重复执行（IF NOT EXISTS）
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 职位族与职级 ----------
CREATE TABLE IF NOT EXISTS `job_family` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `family_code` VARCHAR(32)  NOT NULL COMMENT '职位族编码，如 TECH/PM/FUNC/MGMT',
  `family_name` VARCHAR(64)  NOT NULL COMMENT '职位族名称',
  `description` VARCHAR(500) NULL,
  `sort_no`     INT          NOT NULL DEFAULT 0,
  `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_family_code` (`family_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='职位族';

CREATE TABLE IF NOT EXISTS `job_grade` (
  `id`             BIGINT        NOT NULL AUTO_INCREMENT,
  `grade_code`     VARCHAR(16)   NOT NULL COMMENT '职级编码 P3/P4/M2',
  `grade_name`     VARCHAR(64)   NOT NULL,
  `job_family_id`  BIGINT        NULL COMMENT '关联 job_family.id',
  `series`         VARCHAR(8)    NOT NULL DEFAULT 'P' COMMENT 'P 专业 / M 管理',
  `level_no`       INT           NOT NULL DEFAULT 0 COMMENT '层级序号，用于晋升判断',
  `min_salary`     DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '带宽下限（仅展示）',
  `max_salary`     DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '带宽上限（仅展示）',
  `description`    VARCHAR(500)  NULL,
  `status`         TINYINT       NOT NULL DEFAULT 1,
  `deleted`        TINYINT       NOT NULL DEFAULT 0,
  `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_grade_code` (`grade_code`),
  KEY `idx_family` (`job_family_id`),
  KEY `idx_series_level` (`series`, `level_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='职级与带宽';

-- ---------- 部门年度编制 ----------
CREATE TABLE IF NOT EXISTS `department_headcount` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `dept_id`       BIGINT       NOT NULL,
  `year`          SMALLINT     NOT NULL COMMENT '编制年度',
  `headcount`     INT          NOT NULL DEFAULT 0 COMMENT '编制人数',
  `onboard_count` INT          NOT NULL DEFAULT 0 COMMENT '在岗人数（扫描时回写）',
  `gap_num`       INT          NOT NULL DEFAULT 0 COMMENT '缺口 max(0, 编制-在岗)',
  `remark`        VARCHAR(255) NULL,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dept_year` (`dept_id`, `year`),
  KEY `idx_year` (`year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门年度编制与在岗';

-- ---------- 员工扩展档案 ----------
CREATE TABLE IF NOT EXISTS `employee_job_history` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`  BIGINT       NOT NULL,
  `dept_id`      BIGINT       NOT NULL COMMENT '任职部门（数据隔离依据）',
  `position_id`  BIGINT       NULL,
  `grade_code`   VARCHAR(16)  NULL,
  `start_date`   DATE         NOT NULL,
  `end_date`     DATE         NULL COMMENT '空表示至今',
  `change_type`  VARCHAR(16)  NOT NULL DEFAULT 'HIRE' COMMENT 'HIRE/TRANSFER/PROMOTION/DEMOTION',
  `remark`       VARCHAR(255) NULL,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_emp_start` (`employee_id`, `start_date`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任职历史';

CREATE TABLE IF NOT EXISTS `employee_education` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`  BIGINT       NOT NULL,
  `dept_id`      BIGINT       NOT NULL,
  `school`       VARCHAR(128) NOT NULL,
  `major`        VARCHAR(128) NULL,
  `degree`       VARCHAR(16)  NOT NULL COMMENT '专科/本科/硕士/博士',
  `start_date`   DATE         NULL,
  `end_date`     DATE         NULL,
  `is_fulltime`  TINYINT      NOT NULL DEFAULT 1 COMMENT '1全日制 0非全日制',
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_emp` (`employee_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教育经历';

CREATE TABLE IF NOT EXISTS `employee_contract` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`    BIGINT       NOT NULL,
  `dept_id`        BIGINT       NOT NULL,
  `contract_no`    VARCHAR(64)  NOT NULL,
  `contract_type`  VARCHAR(16)  NOT NULL DEFAULT 'FIXED' COMMENT 'FIXED/INTERN/PARTTIME',
  `start_date`     DATE         NOT NULL,
  `end_date`       DATE         NULL,
  `status`         TINYINT      NOT NULL DEFAULT 1 COMMENT '1生效 2已到期 3已解除',
  `remark`         VARCHAR(255) NULL,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_contract_no` (`contract_no`),
  KEY `idx_emp` (`employee_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='劳动合同';

-- ---------- 异动 ----------
CREATE TABLE IF NOT EXISTS `employee_movement` (
  `id`                BIGINT       NOT NULL AUTO_INCREMENT,
  `movement_no`       VARCHAR(32)  NOT NULL COMMENT '异动单号 YD2026xxxx',
  `employee_id`       BIGINT       NOT NULL,
  `employee_name`     VARCHAR(32)  NULL COMMENT '冗余姓名，列表展示用',
  `movement_type`     VARCHAR(16)  NOT NULL COMMENT 'ONBOARD/REGULAR/TRANSFER/PROMOTION/LEAVE',
  `from_dept_id`      BIGINT       NULL,
  `to_dept_id`        BIGINT       NULL COMMENT '数据隔离取 to_dept_id',
  `from_position_id`  BIGINT       NULL,
  `to_position_id`    BIGINT       NULL,
  `from_grade_code`   VARCHAR(16)  NULL,
  `to_grade_code`     VARCHAR(16)  NULL,
  `effective_date`    DATE         NOT NULL COMMENT '生效日期',
  `reason`            VARCHAR(500) NULL,
  `status`            TINYINT      NOT NULL DEFAULT 0 COMMENT '0草稿 1审批中 2已生效 3已撤销',
  `applicant_id`      BIGINT       NULL,
  `approver_id`       BIGINT       NULL,
  `approve_time`      DATETIME     NULL,
  `remark`            VARCHAR(500) NULL,
  `deleted`           TINYINT      NOT NULL DEFAULT 0,
  `create_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_movement_no` (`movement_no`),
  KEY `idx_emp` (`employee_id`),
  KEY `idx_dept_status` (`to_dept_id`, `status`),
  KEY `idx_effective` (`effective_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工异动单';

-- ---------- 数据质量 ----------
CREATE TABLE IF NOT EXISTS `data_quality_rule` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `rule_code`    VARCHAR(32)  NOT NULL,
  `rule_name`    VARCHAR(64)  NOT NULL,
  `target_table` VARCHAR(64)  NOT NULL COMMENT '目标表名',
  `target_field` VARCHAR(64)  NOT NULL COMMENT '目标字段',
  `rule_type`    VARCHAR(16)  NOT NULL COMMENT 'NULL/UNIQUE/RANGE/REGEX/EXIST',
  `rule_expr`    VARCHAR(255) NULL COMMENT '表达式或阈值',
  `severity`     TINYINT      NOT NULL DEFAULT 2 COMMENT '1提示 2警告 3严重',
  `enabled`      TINYINT      NOT NULL DEFAULT 1,
  `remark`       VARCHAR(255) NULL,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rule_code` (`rule_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据质量规则';

CREATE TABLE IF NOT EXISTS `data_quality_issue` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `rule_id`      BIGINT       NOT NULL,
  `dept_id`      BIGINT       NOT NULL,
  `employee_id`  BIGINT       NULL,
  `target_table` VARCHAR(64)  NOT NULL,
  `target_id`    BIGINT       NULL COMMENT '问题记录主键',
  `field_name`   VARCHAR(64)  NULL,
  `issue_desc`   VARCHAR(500) NOT NULL,
  `severity`     TINYINT      NOT NULL DEFAULT 2,
  `status`       TINYINT      NOT NULL DEFAULT 0 COMMENT '0待修复 1已修复 2已忽略',
  `fix_time`     DATETIME     NULL,
  `fix_by`       BIGINT       NULL,
  `scan_batch`   VARCHAR(32)  NULL COMMENT '扫描批次',
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_rule` (`rule_id`),
  KEY `idx_dept_status` (`dept_id`, `status`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据质量问题';

-- ---------- 数据字典 ----------
CREATE TABLE IF NOT EXISTS `sys_dict_type` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `dict_code`   VARCHAR(64)  NOT NULL COMMENT '字典编码，如 education',
  `dict_name`   VARCHAR(64)  NOT NULL,
  `remark`      VARCHAR(255) NULL,
  `status`      TINYINT      NOT NULL DEFAULT 1,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dict_code` (`dict_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='字典类型';

CREATE TABLE IF NOT EXISTS `sys_dict_item` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `dict_type_id` BIGINT       NOT NULL,
  `item_value`   VARCHAR(64)  NOT NULL,
  `item_label`   VARCHAR(64)  NOT NULL,
  `sort_no`      INT          NOT NULL DEFAULT 0,
  `status`       TINYINT      NOT NULL DEFAULT 1,
  `remark`       VARCHAR(255) NULL,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_type_value` (`dict_type_id`, `item_value`),
  KEY `idx_type` (`dict_type_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='字典项';
