-- =============================================================
-- 培育决策：智能培训推荐（8 表）
-- =============================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `course_category` (
  `id`            BIGINT      NOT NULL AUTO_INCREMENT,
  `parent_id`     BIGINT      NOT NULL DEFAULT 0,
  `category_name` VARCHAR(64) NOT NULL,
  `sort_no`       INT         NOT NULL DEFAULT 0,
  `deleted`       TINYINT     NOT NULL DEFAULT 0,
  `create_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程分类（全公司共享）';

CREATE TABLE IF NOT EXISTS `course` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `category_id`    BIGINT       NOT NULL,
  `course_name`    VARCHAR(128) NOT NULL,
  `course_type`    VARCHAR(16)  NOT NULL DEFAULT 'ONLINE' COMMENT 'ONLINE/OFFLINE/PROJECT',
  `skill_ids`      VARCHAR(255) NULL COMMENT '覆盖技能ID，逗号分隔',
  `applicable_pos` VARCHAR(255) NULL COMMENT '适用岗位编码，逗号分隔',
  `difficulty`     TINYINT      NOT NULL DEFAULT 2 COMMENT '1入门 2进阶 3高级',
  `duration_hours` DECIMAL(5,1) NOT NULL DEFAULT 0 COMMENT '培训时长（小时）',
  `provider`       VARCHAR(64)  NULL COMMENT '讲师/机构',
  `outline`        VARCHAR(1000) NULL COMMENT '课程大纲（供 Agent 检索）',
  `status`         TINYINT      NOT NULL DEFAULT 1,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_category` (`category_id`),
  KEY `idx_difficulty` (`difficulty`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程库';

CREATE TABLE IF NOT EXISTS `learning_path_template` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `template_name`      VARCHAR(128) NOT NULL,
  `target_position_id` BIGINT       NULL COMMENT '适用目标岗位',
  `applicable_level`   VARCHAR(16)  NULL COMMENT '适用层级',
  `total_hours`        DECIMAL(6,1) NOT NULL DEFAULT 0,
  `description`        VARCHAR(500) NULL,
  `status`             TINYINT      NOT NULL DEFAULT 1,
  `deleted`            TINYINT      NOT NULL DEFAULT 0,
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_position` (`target_position_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习路径模板';

CREATE TABLE IF NOT EXISTS `learning_path_node` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `template_id`   BIGINT       NOT NULL,
  `stage_no`      INT          NOT NULL DEFAULT 1 COMMENT '阶段序号',
  `stage_name`    VARCHAR(64)  NULL COMMENT '阶段名称',
  `course_id`     BIGINT       NOT NULL,
  `seq_no`        INT          NOT NULL DEFAULT 1 COMMENT '阶段内顺序',
  `pre_node_ids`  VARCHAR(255) NULL COMMENT '先修节点ID，逗号分隔',
  `required_flag` TINYINT      NOT NULL DEFAULT 1,
  `target_skills` VARCHAR(255) NULL COMMENT '本节点补强的技能ID',
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_template` (`template_id`),
  KEY `idx_course` (`course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习路径节点（含先修关系）';

CREATE TABLE IF NOT EXISTS `learning_path_instance` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `template_id`     BIGINT       NULL,
  `employee_id`     BIGINT       NOT NULL,
  `dept_id`         BIGINT       NOT NULL,
  `target_position` BIGINT       NULL COMMENT '目标岗位',
  `gap_skills`      VARCHAR(500) NULL COMMENT '诊断出的短板技能ID',
  `start_date`      DATE         NULL,
  `end_date`        DATE         NULL,
  `progress`        DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '完成进度（%）',
  `status`          TINYINT      NOT NULL DEFAULT 1 COMMENT '1进行中 2已完成 3已终止',
  `generated_by`    VARCHAR(16)  NOT NULL DEFAULT 'AI' COMMENT 'AI/MANUAL',
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_emp` (`employee_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工学习路径实例';

CREATE TABLE IF NOT EXISTS `learning_task` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `instance_id` BIGINT       NOT NULL,
  `node_id`     BIGINT       NULL,
  `course_id`   BIGINT       NOT NULL,
  `stage_no`    INT          NOT NULL DEFAULT 1,
  `seq_no`      INT          NOT NULL DEFAULT 1,
  `task_status` TINYINT      NOT NULL DEFAULT 0 COMMENT '0未开始 1进行中 2已完成',
  `score`       DECIMAL(5,2) NULL COMMENT '考核得分',
  `finish_time` DATETIME     NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_instance` (`instance_id`),
  KEY `idx_status` (`task_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习任务';

CREATE TABLE IF NOT EXISTS `training_effect` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `instance_id`    BIGINT       NOT NULL,
  `employee_id`    BIGINT       NOT NULL,
  `dept_id`        BIGINT       NOT NULL,
  `join_rate`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '参与率（%）',
  `pass_rate`      DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '通过率（%）',
  `score_before`   DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '培训前能力分',
  `score_after`    DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '培训后能力分',
  `improve_value`  DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '提升幅度',
  `simulate_flag`  TINYINT      NOT NULL DEFAULT 0 COMMENT '1为模拟结果',
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_instance` (`instance_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训效果分析';

CREATE TABLE IF NOT EXISTS `match_param` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `param_key`   VARCHAR(64)  NOT NULL COMMENT '权重/阈值键名',
  `param_value` DECIMAL(8,3) NOT NULL DEFAULT 0,
  `description` VARCHAR(255) NULL,
  `enabled`     TINYINT      NOT NULL DEFAULT 1,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_param_key` (`param_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资源匹配算法参数';
