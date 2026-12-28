-- =============================================================
-- 培育决策扩展（S1）：培训需求、晋升评审、晋升流程（7 表）
-- 只增不改：不改动 30-training.sql / 40-promotion.sql 中既有表
-- =============================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `training_need` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT,
  `need_no`          VARCHAR(32)  NOT NULL COMMENT '需求编号 XQ+年月日+序号',
  `need_title`       VARCHAR(128) NOT NULL COMMENT '需求标题',
  `need_type`        VARCHAR(16)  NOT NULL DEFAULT 'INDIVIDUAL' COMMENT 'ORG组织 / DEPT部门 / INDIVIDUAL个人',
  `dept_id`          BIGINT       NOT NULL,
  `position_id`      BIGINT       NULL COMMENT '关联岗位',
  `employee_id`      BIGINT       NULL COMMENT '个人需求关联员工',
  `source`           VARCHAR(16)  NOT NULL DEFAULT 'PERF' COMMENT 'PERF绩效 / SKILL技能 / COMPETENCE胜任力',
  `business_impact`  TINYINT      NOT NULL DEFAULT 3 COMMENT '业务影响 1~5',
  `coverage_num`     INT          NOT NULL DEFAULT 0 COMMENT '预计覆盖人数',
  `urgency`          TINYINT      NOT NULL DEFAULT 3 COMMENT '紧迫度 1~5',
  `cost_control`     TINYINT      NOT NULL DEFAULT 3 COMMENT '成本可控度 1~5',
  `priority_score`   DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '优先级得分 0~100',
  `priority_level`   VARCHAR(8)   NOT NULL DEFAULT 'P3' COMMENT 'P1高 / P2中 / P3低',
  `status`           TINYINT      NOT NULL DEFAULT 0 COMMENT '0待评审 1已批准 2已转项目 3已驳回',
  `proposer_id`      BIGINT       NULL COMMENT '提出人',
  `description`      VARCHAR(500) NULL,
  `deleted`          TINYINT      NOT NULL DEFAULT 0,
  `create_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_need_no` (`need_no`),
  KEY `idx_dept_status` (`dept_id`, `status`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训需求';

CREATE TABLE IF NOT EXISTS `promotion_review` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `review_no`          VARCHAR(32)  NOT NULL COMMENT '评审编号 PS+年度+序号',
  `review_name`        VARCHAR(128) NOT NULL,
  `year`               INT          NOT NULL,
  `dept_id`            BIGINT       NOT NULL,
  `plan_id`            BIGINT       NULL COMMENT '关联晋升筛选方案 promotion_plan.id',
  `target_position_id` BIGINT       NULL,
  `target_level`       VARCHAR(16)  NULL,
  `review_date`        DATE         NULL COMMENT '评审会日期',
  `pass_line`          DECIMAL(5,2) NOT NULL DEFAULT 75 COMMENT '通过分数线',
  `vote_ratio`         DECIMAL(5,2) NOT NULL DEFAULT 66.67 COMMENT '票决通过比例（%）',
  `status`             TINYINT      NOT NULL DEFAULT 0 COMMENT '0草稿 1评分中 2已票决 3已关闭',
  `chairman_id`        BIGINT       NULL COMMENT '评审主席',
  `remark`             VARCHAR(500) NULL,
  `deleted`            TINYINT      NOT NULL DEFAULT 0,
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_no` (`review_no`),
  KEY `idx_dept_year` (`dept_id`, `year`),
  KEY `idx_plan` (`plan_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升评审会';

CREATE TABLE IF NOT EXISTS `promotion_review_member` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `review_id`    BIGINT       NOT NULL,
  `dept_id`      BIGINT       NOT NULL,
  `employee_id`  BIGINT       NOT NULL COMMENT '评委员工',
  `role_type`    VARCHAR(16)  NOT NULL DEFAULT 'MEMBER' COMMENT 'CHAIR主席 / MEMBER评委 / HR记录员',
  `score_weight` DECIMAL(5,2) NOT NULL DEFAULT 1 COMMENT '评分权重',
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_employee` (`review_id`, `employee_id`),
  KEY `idx_review` (`review_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升评审评委';

CREATE TABLE IF NOT EXISTS `promotion_review_score` (
  `id`                  BIGINT       NOT NULL AUTO_INCREMENT,
  `review_id`           BIGINT       NOT NULL,
  `member_id`           BIGINT       NOT NULL COMMENT 'promotion_review_member.id',
  `member_employee_id`  BIGINT       NOT NULL COMMENT '评委员工ID冗余',
  `candidate_id`        BIGINT       NOT NULL COMMENT 'promotion_candidate.id',
  `candidate_employee_id` BIGINT     NOT NULL COMMENT '候选人员工ID冗余',
  `dept_id`             BIGINT       NOT NULL,
  `score`               DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '评分 0~100',
  `comment`             VARCHAR(500) NULL,
  `final_score`         DECIMAL(5,2) NULL COMMENT '去极值加权平均后的最终分',
  `result`              VARCHAR(16)  NULL COMMENT 'PASS/FAIL，关闭评审时回写',
  `deleted`             TINYINT      NOT NULL DEFAULT 0,
  `create_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_member_candidate` (`review_id`, `member_id`, `candidate_id`),
  KEY `idx_review_candidate` (`review_id`, `candidate_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升评审评分';

CREATE TABLE IF NOT EXISTS `promotion_review_vote` (
  `id`                    BIGINT       NOT NULL AUTO_INCREMENT,
  `review_id`             BIGINT       NOT NULL,
  `candidate_id`          BIGINT       NOT NULL,
  `candidate_employee_id` BIGINT       NOT NULL,
  `dept_id`               BIGINT       NOT NULL,
  `member_id`             BIGINT       NOT NULL,
  `member_employee_id`    BIGINT       NOT NULL,
  `vote`                  VARCHAR(16)  NOT NULL DEFAULT 'PASS' COMMENT 'PASS/REJECT/ABSTAIN',
  `vote_time`             DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `remark`                VARCHAR(500) NULL,
  `deleted`               TINYINT      NOT NULL DEFAULT 0,
  `create_time`           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_candidate_member` (`review_id`, `candidate_id`, `member_id`),
  KEY `idx_review_candidate` (`review_id`, `candidate_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升评审票决';

CREATE TABLE IF NOT EXISTS `promotion_flow` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `flow_no`            VARCHAR(32)  NOT NULL COMMENT '流程编号 PSLC+年月日+序号',
  `employee_id`        BIGINT       NOT NULL,
  `dept_id`            BIGINT       NOT NULL,
  `candidate_id`       BIGINT       NULL COMMENT '关联晋升候选人',
  `target_position_id` BIGINT       NULL,
  `target_level`       VARCHAR(16)  NULL,
  `current_node`       VARCHAR(32)  NOT NULL DEFAULT 'NOMINATE',
  `status`             TINYINT      NOT NULL DEFAULT 0 COMMENT '0进行中 1已完成 2已终止',
  `start_date`         DATE         NULL,
  `finish_date`        DATE         NULL,
  `initiator_id`       BIGINT       NULL,
  `remark`             VARCHAR(500) NULL,
  `deleted`            TINYINT      NOT NULL DEFAULT 0,
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_flow_no` (`flow_no`),
  KEY `idx_dept_status` (`dept_id`, `status`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升流程实例';

CREATE TABLE IF NOT EXISTS `promotion_flow_node` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `flow_id`     BIGINT       NOT NULL,
  `node_code`   VARCHAR(32)  NOT NULL COMMENT 'NOMINATE/QUALIFY/REVIEW/PUBLICITY/EFFECTIVE',
  `node_name`   VARCHAR(64)  NOT NULL,
  `seq_no`      INT          NOT NULL DEFAULT 0,
  `status`      TINYINT      NOT NULL DEFAULT 0 COMMENT '0待处理 1已完成 2驳回',
  `handler_id`  BIGINT       NULL,
  `handle_time` DATETIME     NULL,
  `comment`     VARCHAR(500) NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_flow_seq` (`flow_id`, `seq_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='晋升流程节点流水';
