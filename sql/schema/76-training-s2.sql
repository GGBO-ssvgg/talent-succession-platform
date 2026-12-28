-- =============================================================
-- S2 扩展：培育与晋升二期（培训项目 / 签到 / 柯氏四级 / 认证学分 / 导师带教，11 表）
-- 只增不改：历史 schema 文件不再修改，本文件可重复执行（IF NOT EXISTS）
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 培训项目 ----------
CREATE TABLE IF NOT EXISTS `training_program` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT,
  `program_no`   VARCHAR(32)   NOT NULL COMMENT '项目编号 PX+年度+序号',
  `program_name` VARCHAR(128)  NOT NULL,
  `program_type` VARCHAR(16)   NOT NULL DEFAULT 'INNER' COMMENT 'INNER内训 / EXTERNAL外训 / ONLINE线上',
  `dept_id`      BIGINT        NOT NULL COMMENT '主办部门，数据隔离依据',
  `course_id`    BIGINT        NULL COMMENT '关联课程（可空）',
  `owner_id`     BIGINT        NULL COMMENT '项目负责人',
  `trainer`      VARCHAR(64)   NULL,
  `start_date`   DATE          NOT NULL,
  `end_date`     DATE          NOT NULL,
  `location`     VARCHAR(128)  NULL,
  `budget`       DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '预算（元）',
  `actual_cost`  DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '实际成本（元）',
  `target_num`   INT           NOT NULL DEFAULT 20 COMMENT '计划人数',
  `enrolled_num` INT           NOT NULL DEFAULT 0 COMMENT '已报名人数（回写）',
  `status`       TINYINT       NOT NULL DEFAULT 0 COMMENT '0策划 1报名中 2进行中 3已结项 4已取消',
  `description`  VARCHAR(500)  NULL,
  `deleted`      TINYINT       NOT NULL DEFAULT 0,
  `create_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_program_no` (`program_no`),
  KEY `idx_dept_status` (`dept_id`, `status`),
  KEY `idx_start` (`start_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训项目/班级';

-- ---------- 报名与学员 ----------
CREATE TABLE IF NOT EXISTS `training_enrollment` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT,
  `program_id`    BIGINT        NOT NULL,
  `employee_id`   BIGINT        NOT NULL,
  `dept_id`       BIGINT        NOT NULL,
  `employee_name` VARCHAR(32)   NOT NULL,
  `source`        VARCHAR(16)   NOT NULL DEFAULT 'SELF' COMMENT 'SELF自报 / ASSIGN指派',
  `enroll_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `status`        TINYINT       NOT NULL DEFAULT 1 COMMENT '1已报名 2已录取 3已退出 4已完成',
  `score`         DECIMAL(5,2)  NULL COMMENT '结业考核分',
  `completed_at`  DATETIME      NULL,
  `remark`        VARCHAR(500)  NULL,
  `deleted`       TINYINT       NOT NULL DEFAULT 0,
  `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_program_employee` (`program_id`, `employee_id`),
  KEY `idx_dept_status` (`dept_id`, `status`),
  KEY `idx_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训报名与学员';

-- ---------- 场次 ----------
CREATE TABLE IF NOT EXISTS `training_session` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT,
  `program_id`   BIGINT        NOT NULL,
  `session_no`   VARCHAR(32)   NOT NULL COMMENT '场次编号，如 S1',
  `session_name` VARCHAR(128)  NOT NULL,
  `course_id`    BIGINT        NULL,
  `trainer`      VARCHAR(64)   NULL,
  `start_time`   DATETIME      NOT NULL,
  `end_time`     DATETIME      NOT NULL,
  `location`     VARCHAR(128)  NULL,
  `hours`        DECIMAL(5,1)  NOT NULL DEFAULT 0,
  `status`       TINYINT       NOT NULL DEFAULT 0 COMMENT '0待开始 1进行中 2已结束',
  `deleted`      TINYINT       NOT NULL DEFAULT 0,
  `create_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_program_session` (`program_id`, `session_no`),
  KEY `idx_program_start` (`program_id`, `start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训场次/课表';

-- ---------- 签到 ----------
CREATE TABLE IF NOT EXISTS `training_attendance` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `session_id`    BIGINT       NOT NULL,
  `program_id`    BIGINT       NOT NULL,
  `employee_id`   BIGINT       NOT NULL,
  `dept_id`       BIGINT       NOT NULL,
  `employee_name` VARCHAR(32)  NOT NULL,
  `status`        TINYINT      NOT NULL DEFAULT 1 COMMENT '1出勤 2迟到 3缺席 4请假',
  `checkin_time`  DATETIME     NULL,
  `remark`        VARCHAR(255) NULL,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session_employee` (`session_id`, `employee_id`),
  KEY `idx_program_employee` (`program_id`, `employee_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训签到';

-- ---------- 柯氏四级评估 ----------
CREATE TABLE IF NOT EXISTS `training_evaluation` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT,
  `program_id`    BIGINT        NOT NULL,
  `employee_id`   BIGINT        NOT NULL,
  `dept_id`       BIGINT        NOT NULL,
  `employee_name` VARCHAR(32)   NOT NULL,
  `l1_score`      DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT 'L1 反应：满意度',
  `l2_score`      DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT 'L2 学习：测验/通过率',
  `l3_score`      DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT 'L3 行为：上级评价达成率',
  `l4_value`      DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT 'L4 结果：绩效提升/成本',
  `roi`           DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT 'ROI（%）',
  `evaluated_at`  DATE          NOT NULL,
  `comment`       VARCHAR(500)  NULL,
  `deleted`       TINYINT       NOT NULL DEFAULT 0,
  `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_program_employee` (`program_id`, `employee_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训柯氏四级评估';

-- ---------- 认证项目 ----------
CREATE TABLE IF NOT EXISTS `certification` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `cert_code`    VARCHAR(32)  NOT NULL,
  `cert_name`    VARCHAR(128) NOT NULL,
  `cert_type`    VARCHAR(16)  NOT NULL DEFAULT 'PRO' COMMENT 'PRO专业 / LANG语言 / LEADERSHIP领导力',
  `issuer`       VARCHAR(128) NULL,
  `level`        VARCHAR(32)  NULL,
  `credit`       DECIMAL(5,1) NOT NULL DEFAULT 0 COMMENT '认证固定学分',
  `valid_months` INT          NOT NULL DEFAULT 36 COMMENT '有效期（月），0 表示长期',
  `description`  VARCHAR(500) NULL,
  `status`       TINYINT      NOT NULL DEFAULT 1,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cert_code` (`cert_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='认证项目库';

-- ---------- 员工认证 ----------
CREATE TABLE IF NOT EXISTS `employee_certification` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id`    BIGINT       NOT NULL,
  `dept_id`        BIGINT       NOT NULL,
  `certification_id` BIGINT     NOT NULL,
  `cert_name`      VARCHAR(128) NOT NULL,
  `cert_no`        VARCHAR(64)  NOT NULL,
  `issue_date`     DATE         NOT NULL,
  `expire_date`    DATE         NULL,
  `status`         TINYINT      NOT NULL DEFAULT 1 COMMENT '1有效 2已过期 3待审核',
  `credit_earned`  DECIMAL(5,1) NOT NULL DEFAULT 0,
  `remark`         VARCHAR(255) NULL,
  `deleted`        TINYINT      NOT NULL DEFAULT 0,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_employee_cert_no` (`employee_id`, `cert_no`),
  KEY `idx_dept_status` (`dept_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工认证与有效期';

-- ---------- 学分记录 ----------
CREATE TABLE IF NOT EXISTS `credit_record` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `employee_id` BIGINT       NOT NULL,
  `dept_id`     BIGINT       NOT NULL,
  `source_type` VARCHAR(16)  NOT NULL DEFAULT 'COURSE' COMMENT 'COURSE课程 / CERT认证 / MENTOR带教 / OTHER',
  `source_id`   BIGINT       NULL,
  `credit`      DECIMAL(5,1) NOT NULL DEFAULT 0,
  `year`        SMALLINT     NOT NULL,
  `reason`      VARCHAR(255) NULL,
  `record_date` DATE         NOT NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_employee_year` (`employee_id`, `year`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学分记录';

-- ---------- 导师关系 ----------
CREATE TABLE IF NOT EXISTS `mentor_relation` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `mentor_id`     BIGINT       NOT NULL,
  `mentee_id`     BIGINT       NOT NULL,
  `dept_id`       BIGINT       NOT NULL COMMENT '学员部门，数据隔离依据',
  `mentor_name`   VARCHAR(32)  NOT NULL,
  `mentee_name`   VARCHAR(32)  NOT NULL,
  `skill_ids`     VARCHAR(255) NULL COMMENT '带教技能ID，逗号分隔',
  `match_score`   DECIMAL(5,2) NOT NULL DEFAULT 0,
  `relation_type` VARCHAR(16)  NOT NULL DEFAULT 'OFFICIAL' COMMENT 'OFFICIAL正式 / INFORMAL非正式',
  `start_date`    DATE         NOT NULL,
  `end_date`      DATE         NULL,
  `status`        TINYINT      NOT NULL DEFAULT 1 COMMENT '1进行中 2已完成 3已终止',
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_mentor` (`mentor_id`),
  KEY `idx_dept_status` (`dept_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导师带教关系';

-- ---------- 带教计划 ----------
CREATE TABLE IF NOT EXISTS `mentor_plan` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `relation_id` BIGINT       NOT NULL,
  `stage_no`    INT          NOT NULL DEFAULT 1,
  `stage_name`  VARCHAR(64)  NOT NULL,
  `objective`   VARCHAR(500) NULL,
  `action`      VARCHAR(500) NULL,
  `start_date`  DATE         NULL,
  `end_date`    DATE         NULL,
  `status`      TINYINT      NOT NULL DEFAULT 0 COMMENT '0未开始 1进行中 2已完成',
  `progress`    DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '进度（%）',
  `remark`      VARCHAR(255) NULL,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_relation_stage` (`relation_id`, `stage_no`),
  KEY `idx_relation_status` (`relation_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导师带教阶段计划';

-- ---------- 带教评价 ----------
CREATE TABLE IF NOT EXISTS `mentor_evaluation` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `relation_id`   BIGINT       NOT NULL,
  `stage_no`      INT          NOT NULL DEFAULT 1,
  `mentor_score`  DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '导师对学员评分',
  `mentee_score`  DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '学员对导师评分',
  `comment`       VARCHAR(500) NULL,
  `evaluated_at`  DATE         NOT NULL,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_relation_stage` (`relation_id`, `stage_no`),
  KEY `idx_relation` (`relation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导师带教评价';
