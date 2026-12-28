-- =============================================================
-- 梯队风险扩展（S1）：胜任力模型、继任计划、留人干预（8 表）
-- 只增不改：不改动 20-succession.sql 中既有表
-- =============================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `competency_model` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `model_code`     VARCHAR(64)  NOT NULL COMMENT '模型编码',
  `model_name`     VARCHAR(128) NOT NULL COMMENT '模型名称',
  `job_family_id`  BIGINT       NULL COMMENT '职位族ID，可为空',
  `series`         VARCHAR(16)  NOT NULL DEFAULT 'P' COMMENT '序列 P/M',
  `version`        VARCHAR(16)  NOT NULL DEFAULT 'v1.0' COMMENT '版本号',
  `status`         TINYINT      NOT NULL DEFAULT 0 COMMENT '0草稿 1已发布 2已归档',
  `description`    VARCHAR(500) NULL COMMENT '模型说明',
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_model_code` (`model_code`),
  KEY `idx_family` (`job_family_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='胜任力模型（按职位族/序列，版本化）';

CREATE TABLE IF NOT EXISTS `competency_model_item` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `model_id`        BIGINT       NOT NULL,
  `item_type`       VARCHAR(16)  NOT NULL DEFAULT 'SKILL' COMMENT 'SKILL技能 / COMPETENCY素质',
  `skill_id`        BIGINT       NULL COMMENT 'item_type=SKILL 时关联 skill.id',
  `item_name`       VARCHAR(128) NOT NULL COMMENT '条目名称（素质项或技能名快照）',
  `required_level`  TINYINT      NOT NULL DEFAULT 3 COMMENT '要求等级 1~5',
  `weight`          DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '权重（%）',
  `item_desc`       VARCHAR(500) NULL,
  `sort_no`         INT          NOT NULL DEFAULT 0,
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_model` (`model_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='胜任力模型条目';

CREATE TABLE IF NOT EXISTS `succession_plan` (
  `id`                BIGINT       NOT NULL AUTO_INCREMENT,
  `plan_no`           VARCHAR(32)  NOT NULL COMMENT '计划编号 JHRC+年度+序号',
  `plan_name`         VARCHAR(128) NOT NULL,
  `year`              INT          NOT NULL,
  `dept_id`           BIGINT       NOT NULL,
  `key_position_id`   BIGINT       NULL COMMENT '目标关键岗位',
  `target_num`        INT          NOT NULL DEFAULT 1 COMMENT '计划继任人数',
  `ready_num`         INT          NOT NULL DEFAULT 0 COMMENT '已就绪人数',
  `achievement_rate`  DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '达成率（%）',
  `status`            TINYINT      NOT NULL DEFAULT 0 COMMENT '0草稿 1执行中 2已完成 3已关闭',
  `owner_id`          BIGINT       NULL COMMENT '负责人',
  `remark`            VARCHAR(500) NULL,
  `deleted`           TINYINT      NOT NULL DEFAULT 0,
  `create_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_plan_no` (`plan_no`),
  KEY `idx_dept_year` (`dept_id`, `year`),
  KEY `idx_position` (`key_position_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='年度继任计划';

CREATE TABLE IF NOT EXISTS `succession_plan_candidate` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT,
  `plan_id`          BIGINT       NOT NULL,
  `employee_id`      BIGINT       NOT NULL,
  `dept_id`          BIGINT       NOT NULL,
  `readiness`        VARCHAR(16)  NOT NULL DEFAULT 'ONE_YEAR' COMMENT 'IMMEDIATE/ONE_YEAR/TWO_YEAR',
  `readiness_score`  DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '就绪度 0~100',
  `action_plan`      VARCHAR(500) NULL COMMENT '培养动作',
  `target_date`      DATE         NULL COMMENT '计划就绪日期',
  `status`           TINYINT      NOT NULL DEFAULT 1 COMMENT '1候选 2培养中 3已就绪 4淘汰',
  `remark`           VARCHAR(500) NULL,
  `deleted`          TINYINT      NOT NULL DEFAULT 0,
  `create_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_plan_employee` (`plan_id`, `employee_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='继任计划候选与培养动作';

CREATE TABLE IF NOT EXISTS `succession_readiness_snapshot` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT,
  `plan_id`          BIGINT       NOT NULL,
  `dept_id`          BIGINT       NOT NULL,
  `snapshot_date`    DATE         NOT NULL,
  `candidate_total`  INT          NOT NULL DEFAULT 0,
  `ready_total`      INT          NOT NULL DEFAULT 0,
  `immediate_total`  INT          NOT NULL DEFAULT 0,
  `one_year_total`   INT          NOT NULL DEFAULT 0,
  `two_year_total`   INT          NOT NULL DEFAULT 0,
  `achievement_rate` DECIMAL(5,2) NOT NULL DEFAULT 0,
  `deleted`          TINYINT      NOT NULL DEFAULT 0,
  `create_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_plan_date` (`plan_id`, `snapshot_date`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='继任就绪度快照';

CREATE TABLE IF NOT EXISTS `retention_measure` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `measure_code`   VARCHAR(64)  NOT NULL COMMENT '措施编码',
  `measure_name`   VARCHAR(128) NOT NULL,
  `measure_type`   VARCHAR(16)  NOT NULL DEFAULT 'DEVELOP' COMMENT 'PAY薪酬 / DEVELOP发展 / ENV环境 / CARE关怀',
  `cost_estimate`  DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '预估成本（元/人）',
  `duration_days`  INT          NOT NULL DEFAULT 30 COMMENT '建议周期（天）',
  `description`    VARCHAR(500) NULL,
  `status`         TINYINT      NOT NULL DEFAULT 1,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_measure_code` (`measure_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='留人措施库';

CREATE TABLE IF NOT EXISTS `churn_intervention` (
  `id`                BIGINT       NOT NULL AUTO_INCREMENT,
  `intervention_no`   VARCHAR(32)  NOT NULL COMMENT '干预编号',
  `warning_id`        BIGINT       NULL COMMENT '来源预警ID',
  `employee_id`       BIGINT       NOT NULL,
  `dept_id`           BIGINT       NOT NULL,
  `measure_id`        BIGINT       NOT NULL,
  `measure_name`      VARCHAR(128) NOT NULL COMMENT '措施名称快照',
  `risk_score_before` DECIMAL(5,2) NOT NULL DEFAULT 0,
  `risk_score_after`  DECIMAL(5,2) NULL,
  `effect_rate`       DECIMAL(5,2) NULL COMMENT '风险下降比例（%）',
  `owner_id`          BIGINT       NULL,
  `start_date`        DATE         NOT NULL,
  `plan_end_date`     DATE         NULL,
  `status`            TINYINT      NOT NULL DEFAULT 0 COMMENT '0进行中 1已完成 2已终止',
  `close_time`        DATETIME     NULL,
  `remark`            VARCHAR(500) NULL,
  `deleted`           TINYINT      NOT NULL DEFAULT 0,
  `create_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_intervention_no` (`intervention_no`),
  KEY `idx_dept_status` (`dept_id`, `status`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='留人干预任务';

CREATE TABLE IF NOT EXISTS `churn_follow_up` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT,
  `intervention_id`  BIGINT       NOT NULL,
  `follow_day`       INT          NOT NULL COMMENT '30/60/90 天观察点',
  `follow_date`      DATE         NOT NULL,
  `risk_score`       DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '该观察点风险分',
  `effect_desc`      VARCHAR(500) NULL COMMENT '跟进结论',
  `operator_id`      BIGINT       NULL,
  `remark`           VARCHAR(500) NULL,
  `deleted`          TINYINT      NOT NULL DEFAULT 0,
  `create_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_intervention_day` (`intervention_id`, `follow_day`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='干预 30/60/90 天跟进';
