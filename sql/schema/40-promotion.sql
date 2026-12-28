-- =============================================================
-- 培育决策：晋升决策支持（5 表）
-- =============================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `promotion_plan` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `plan_name`          VARCHAR(128) NOT NULL COMMENT '筛选方案名称',
  `target_position_id` BIGINT       NOT NULL COMMENT '晋升目标岗位',
  `target_level`       VARCHAR(16)  NULL COMMENT '目标层级',
  `description`        VARCHAR(500) NULL,
  `status`             TINYINT      NOT NULL DEFAULT 1,
  `creator_id`         BIGINT       NULL,
  `deleted`            TINYINT      NOT NULL DEFAULT 0,
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_position` (`target_position_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升筛选方案';

CREATE TABLE IF NOT EXISTS `promotion_condition` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `plan_id`         BIGINT       NOT NULL,
  `condition_item`  VARCHAR(32)  NOT NULL COMMENT 'PERF/AGE/WORK_YEARS/SKILL/POTENTIAL/EDUCATION',
  `operator`        VARCHAR(8)   NOT NULL DEFAULT '>=' COMMENT '>=,<=,=,IN,CONTAINS',
  `threshold_value` VARCHAR(64)  NOT NULL COMMENT '阈值或枚举值',
  `logic_type`      VARCHAR(8)   NOT NULL DEFAULT 'AND' COMMENT 'AND/OR',
  `weight`          DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '综合评分权重（%）',
  `sort_no`         INT          NOT NULL DEFAULT 0,
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_plan` (`plan_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升筛选条件';

CREATE TABLE IF NOT EXISTS `promotion_candidate` (
  `id`                  BIGINT       NOT NULL AUTO_INCREMENT,
  `plan_id`             BIGINT       NOT NULL,
  `employee_id`         BIGINT       NOT NULL,
  `dept_id`             BIGINT       NOT NULL,
  `comprehensive_score` DECIMAL(5,2) NOT NULL DEFAULT 0,
  `dim_scores`          JSON         NULL COMMENT '各维度分值 {perf:0,skill:0,potential:0}',
  `qualified`           TINYINT      NOT NULL DEFAULT 1 COMMENT '是否全部硬条件达标',
  `fail_reasons`        VARCHAR(500) NULL COMMENT '未达标原因',
  `status`              TINYINT      NOT NULL DEFAULT 1 COMMENT '1候选 2已提名 3已晋升 4淘汰',
  `deleted`             TINYINT      NOT NULL DEFAULT 0,
  `create_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_plan_emp` (`plan_id`, `employee_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_emp` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升候选人';

CREATE TABLE IF NOT EXISTS `promotion_case` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `target_position_id` BIGINT       NOT NULL COMMENT '晋升目标岗位',
  `dept_id`            BIGINT       NOT NULL COMMENT '案例原部门',
  `candidate_profile`  VARCHAR(1000) NULL COMMENT '候选人背景（绩效/技能/潜力摘要）',
  `decision_result`    VARCHAR(16)  NOT NULL DEFAULT 'PROMOTED' COMMENT 'PROMOTED/REJECTED',
  `decision_year`      SMALLINT     NULL,
  `review_note`        VARCHAR(1000) NULL COMMENT '复盘说明（供相似检索）',
  `tags`               VARCHAR(255) NULL COMMENT '标签，逗号分隔',
  `deleted`            TINYINT      NOT NULL DEFAULT 0,
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_position` (`target_position_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='历史晋升案例';

CREATE TABLE IF NOT EXISTS `promotion_simulation` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`        BIGINT       NOT NULL COMMENT '模拟对象',
  `target_position_id` BIGINT       NOT NULL,
  `plan_id`            BIGINT       NULL,
  `fit_score`          DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '晋升适配度',
  `position_match`     DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '岗位匹配度',
  `risk_desc`          VARCHAR(500) NULL COMMENT '风险隐患',
  `conclusion`         VARCHAR(1000) NULL COMMENT '评估结论',
  `report_path`        VARCHAR(500) NULL COMMENT '生成的报告文件',
  `generate_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted`            TINYINT      NOT NULL DEFAULT 0,
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_emp` (`employee_id`),
  KEY `idx_position` (`target_position_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升适配模拟';
