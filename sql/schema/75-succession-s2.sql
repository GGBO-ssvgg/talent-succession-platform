-- =============================================================
-- S2 扩展：梯队规划二期（人才池 / 空缺模拟 / 流失评分卡与风险快照，5 表）
-- 只增不改：历史 schema 文件不再修改，本文件可重复执行（IF NOT EXISTS）
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 人才池定义 ----------
CREATE TABLE IF NOT EXISTS `talent_pool` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `pool_code`     VARCHAR(32)  NOT NULL COMMENT '池编码，如 HIPO_2026/KEYPOS_2026/BACKUP_2026',
  `pool_name`     VARCHAR(64)  NOT NULL,
  `pool_type`     VARCHAR(16)  NOT NULL DEFAULT 'HIPO' COMMENT 'HIPO高潜 / KEY_POS关键岗 / BACKUP后备',
  `description`   VARCHAR(500) NULL,
  `criteria_desc` VARCHAR(500) NULL COMMENT '入池规则说明',
  `target_size`   INT          NOT NULL DEFAULT 40,
  `member_count`  INT          NOT NULL DEFAULT 0 COMMENT '在池人数（增删时回写）',
  `owner_id`      BIGINT       NULL,
  `status`        TINYINT      NOT NULL DEFAULT 1,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pool_code` (`pool_code`),
  KEY `idx_type_status` (`pool_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分层人才池定义';

-- ---------- 池成员与进出池记录 ----------
CREATE TABLE IF NOT EXISTS `talent_pool_member` (
  `id`                BIGINT        NOT NULL AUTO_INCREMENT,
  `pool_id`           BIGINT        NOT NULL,
  `employee_id`       BIGINT        NOT NULL,
  `dept_id`           BIGINT        NOT NULL COMMENT '数据隔离依据',
  `employee_name`     VARCHAR(32)   NOT NULL,
  `source`            VARCHAR(16)   NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL手工 / RULE规则',
  `match_score`       DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '入池匹配分 0~100',
  `potential_score`   DECIMAL(5,2)  NOT NULL DEFAULT 0,
  `performance_score` DECIMAL(5,2)  NOT NULL DEFAULT 0,
  `readiness`         VARCHAR(16)   NOT NULL DEFAULT 'ONE_YEAR' COMMENT 'IMMEDIATE/ONE_YEAR/TWO_YEAR',
  `in_reason`         VARCHAR(500)  NULL,
  `in_date`           DATE          NOT NULL,
  `out_date`          DATE          NULL,
  `out_reason`        VARCHAR(500)  NULL,
  `status`            TINYINT       NOT NULL DEFAULT 1 COMMENT '1在池 2已出池',
  `deleted`           TINYINT       NOT NULL DEFAULT 0,
  `create_time`       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_pool_status` (`pool_id`, `status`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才池成员与进出池记录';

-- ---------- 空缺模拟结果 ----------
CREATE TABLE IF NOT EXISTS `vacancy_simulation` (
  `id`                BIGINT        NOT NULL AUTO_INCREMENT,
  `simulation_no`     VARCHAR(32)   NOT NULL COMMENT '模拟编号 VS2026xxxx',
  `key_position_id`   BIGINT        NOT NULL,
  `position_id`       BIGINT        NOT NULL,
  `dept_id`           BIGINT        NOT NULL COMMENT '数据隔离依据',
  `position_name`     VARCHAR(64)   NOT NULL,
  `critical_level`    TINYINT       NOT NULL DEFAULT 1 COMMENT '1低 2中 3高',
  `incumbent_id`      BIGINT        NULL,
  `incumbent_name`    VARCHAR(32)   NULL,
  `incumbent_risk`    DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '现任流失风险分',
  `uniqueness_score`  DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '岗位唯一性分',
  `reserve_gap_score` DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '储备缺口分',
  `impact_score`      DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '空缺影响分 0~100',
  `impact_level`      TINYINT       NOT NULL DEFAULT 1 COMMENT '1低 2中 3高',
  `scenario`          VARCHAR(32)   NOT NULL DEFAULT 'IMMEDIATE' COMMENT 'IMMEDIATE/THREE_MONTH/SIX_MONTH',
  `simulate_date`     DATE          NOT NULL,
  `affected_desc`     VARCHAR(500)  NULL COMMENT '影响范围描述',
  `suggestion`        VARCHAR(500)  NULL COMMENT '应对建议',
  `deleted`           TINYINT       NOT NULL DEFAULT 0,
  `create_time`       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_simulation_no` (`simulation_no`),
  KEY `idx_position` (`key_position_id`),
  KEY `idx_dept_date` (`dept_id`, `simulate_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='关键岗位空缺模拟结果';

-- ---------- 流失评分卡因子 ----------
CREATE TABLE IF NOT EXISTS `churn_model_factor` (
  `id`          BIGINT        NOT NULL AUTO_INCREMENT,
  `factor_code` VARCHAR(32)   NOT NULL COMMENT 'TENURE/PERF_TREND/POTENTIAL/SKILL_BREADTH/WARNING_HISTORY/STAGNATION',
  `factor_name` VARCHAR(64)   NOT NULL,
  `factor_type` VARCHAR(16)   NOT NULL DEFAULT 'RISK' COMMENT 'RISK风险 / PROTECT保护',
  `weight`      DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '权重（%），合计 100',
  `calc_rule`   VARCHAR(255)  NULL COMMENT '计算口径说明',
  `enabled`     TINYINT       NOT NULL DEFAULT 1,
  `description` VARCHAR(500)  NULL,
  `sort_no`     INT           NOT NULL DEFAULT 0,
  `deleted`     TINYINT       NOT NULL DEFAULT 0,
  `create_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_factor_code` (`factor_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='流失评分卡因子与权重';

-- ---------- 部门月度风险快照 ----------
CREATE TABLE IF NOT EXISTS `churn_risk_snapshot` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT,
  `dept_id`       BIGINT        NOT NULL,
  `dept_name`     VARCHAR(64)   NOT NULL,
  `period`        VARCHAR(7)    NOT NULL COMMENT 'yyyy-MM',
  `employee_count` INT          NOT NULL DEFAULT 0,
  `avg_risk`      DECIMAL(5,2)  NOT NULL DEFAULT 0,
  `high_count`    INT           NOT NULL DEFAULT 0,
  `warning_count` INT           NOT NULL DEFAULT 0,
  `churn_count`   INT           NOT NULL DEFAULT 0,
  `risk_index`    DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '部门风险指数 0~100',
  `deleted`       TINYINT       NOT NULL DEFAULT 0,
  `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dept_period` (`dept_id`, `period`),
  KEY `idx_period` (`period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门月度流失风险快照';
