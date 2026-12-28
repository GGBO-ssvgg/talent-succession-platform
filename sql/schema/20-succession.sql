-- =============================================================
-- 梯队风险：梯队规划与预测、流失预警（9 表）
-- =============================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `key_position` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `position_id`     BIGINT       NOT NULL COMMENT '关联 position.id',
  `dept_id`         BIGINT       NOT NULL,
  `critical_level`  TINYINT      NOT NULL DEFAULT 1 COMMENT '关键度 1低 2中 3高',
  `impact_desc`     VARCHAR(500) NULL COMMENT '空缺影响描述',
  `min_reserve`     INT          NOT NULL DEFAULT 1 COMMENT '最低储备人数',
  `status`          TINYINT      NOT NULL DEFAULT 1,
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_position` (`position_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='关键岗位';

CREATE TABLE IF NOT EXISTS `position_competency` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `position_id`    BIGINT       NOT NULL,
  `skill_id`       BIGINT       NOT NULL,
  `required_level` TINYINT      NOT NULL DEFAULT 3 COMMENT '要求等级 1~5',
  `weight`         DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '权重（%）',
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pos_skill` (`position_id`, `skill_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='岗位胜任力要求';

CREATE TABLE IF NOT EXISTS `succession_candidate` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT,
  `key_position_id`  BIGINT       NOT NULL,
  `candidate_id`     BIGINT       NOT NULL COMMENT '候选人员工ID',
  `dept_id`          BIGINT       NOT NULL COMMENT '候选池归属部门',
  `match_score`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '岗位匹配度 0~100',
  `perf_score`       DECIMAL(5,2) NOT NULL DEFAULT 0,
  `potential_score`  DECIMAL(5,2) NOT NULL DEFAULT 0,
  `total_score`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '综合得分',
  `readiness`        VARCHAR(16)  NOT NULL DEFAULT 'ONE_YEAR' COMMENT 'IMMEDIATE/ONE_YEAR/TWO_YEAR',
  `rank_no`          INT          NULL,
  `reason`           VARCHAR(500) NULL COMMENT '推荐理由（由模型差距计算生成）',
  `status`           TINYINT      NOT NULL DEFAULT 1 COMMENT '1候选 2已确认 3淘汰',
  `deleted`          TINYINT      NOT NULL DEFAULT 0,
  `create_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pos_candidate` (`key_position_id`, `candidate_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_candidate` (`candidate_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='继任候选人';

CREATE TABLE IF NOT EXISTS `position_risk` (
  `id`                BIGINT       NOT NULL AUTO_INCREMENT,
  `key_position_id`   BIGINT       NOT NULL,
  `dept_id`           BIGINT       NOT NULL,
  `risk_level`        TINYINT      NOT NULL DEFAULT 1 COMMENT '1低 2中 3高',
  `vacancy_risk`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '空缺风险分',
  `reserve_risk`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '储备不足风险分',
  `risk_desc`         VARCHAR(500) NULL,
  `impact_scope`      VARCHAR(255) NULL COMMENT '影响范围',
  `assess_date`       DATE         NOT NULL,
  `deleted`           TINYINT      NOT NULL DEFAULT 0,
  `create_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_position` (`key_position_id`),
  KEY `idx_dept_date` (`dept_id`, `assess_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='岗位风险评估';

CREATE TABLE IF NOT EXISTS `talent_pool_config` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `dept_id`        BIGINT       NOT NULL,
  `position_level` VARCHAR(16)  NOT NULL COMMENT 'P/M 层级',
  `turnover_rate`  DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '年流动率（%）',
  `growth_rate`    DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '业务增长率（%）',
  `reserve_ratio`  DECIMAL(5,2) NOT NULL DEFAULT 1 COMMENT '储备比（每岗储备人数）',
  `min_capacity`   INT          NOT NULL DEFAULT 1,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dept_level` (`dept_id`, `position_level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才池容量参数';

CREATE TABLE IF NOT EXISTS `talent_pool_calc` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `config_id`      BIGINT       NOT NULL,
  `dept_id`        BIGINT       NOT NULL,
  `position_level` VARCHAR(16)  NOT NULL,
  `demand_num`     INT          NOT NULL DEFAULT 0 COMMENT '需求人数',
  `current_num`    INT          NOT NULL DEFAULT 0 COMMENT '现有人数',
  `gap_num`        INT          NOT NULL DEFAULT 0 COMMENT '缺口（负数为冗余）',
  `calc_date`      DATE         NOT NULL,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_dept_date` (`dept_id`, `calc_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才池容量测算结果';

CREATE TABLE IF NOT EXISTS `churn_rule` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `rule_name`      VARCHAR(64)  NOT NULL,
  `rule_condition` JSON         NOT NULL COMMENT '条件表达式（字段/操作符/阈值）',
  `risk_score`     DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '命中后贡献分值',
  `warning_level`  TINYINT      NOT NULL DEFAULT 1 COMMENT '1提示 2警告 3高危',
  `enabled`        TINYINT      NOT NULL DEFAULT 1,
  `notify_to`      VARCHAR(255) NULL COMMENT '通知对象（角色编码，逗号分隔）',
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_enabled` (`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='流失预警规则';

CREATE TABLE IF NOT EXISTS `churn_warning` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`     BIGINT       NOT NULL,
  `dept_id`         BIGINT       NOT NULL,
  `risk_score`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '流失风险 0~100',
  `warning_level`   TINYINT      NOT NULL DEFAULT 1,
  `trigger_rules`   VARCHAR(255) NULL COMMENT '命中的规则ID列表',
  `trigger_desc`    VARCHAR(500) NULL COMMENT '触发条件描述',
  `warning_time`    DATETIME     NOT NULL COMMENT '预警时间',
  `handle_status`   TINYINT      NOT NULL DEFAULT 0 COMMENT '0待处理 1跟进中 2已解除 3误报',
  `handler_id`      BIGINT       NULL,
  `handle_time`     DATETIME     NULL,
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_emp_time` (`employee_id`, `warning_time`),
  KEY `idx_dept_status` (`dept_id`, `handle_status`),
  KEY `idx_level` (`warning_level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='流失预警记录';

CREATE TABLE IF NOT EXISTS `churn_warning_log` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `warning_id`  BIGINT       NOT NULL,
  `action`      VARCHAR(32)  NOT NULL COMMENT '创建/跟进/解除/误报标记',
  `remark`      VARCHAR(500) NULL,
  `operator_id` BIGINT       NULL,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_warning` (`warning_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预警处置流水（只增不改）';
