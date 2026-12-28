-- =============================================================
-- 分析平台：数据分析与报告 + Agent 运行时（11 表）
-- =============================================================
SET NAMES utf8mb4;

-- ---------- 指标中台 ----------
CREATE TABLE IF NOT EXISTS `metric_def` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `metric_code`  VARCHAR(64)  NOT NULL COMMENT '指标编码，如 churn_rate',
  `metric_name`  VARCHAR(64)  NOT NULL,
  `metric_group` VARCHAR(32)  NOT NULL COMMENT 'talent_flow/team_health/training/promotion',
  `unit`         VARCHAR(16)  NULL COMMENT '%/人/分',
  `formula_desc` VARCHAR(500) NULL COMMENT '口径描述，供 Agent 解释与 NL2SQL 参考',
  `source_tables` VARCHAR(255) NULL COMMENT '涉及表名，白名单校验用',
  `scope_type`   TINYINT      NOT NULL DEFAULT 2 COMMENT '1仅全公司 2可区分部门',
  `sort_no`      INT          NOT NULL DEFAULT 0,
  `enabled`      TINYINT      NOT NULL DEFAULT 1,
  `deleted`      TINYINT      NOT NULL DEFAULT 0,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_metric_code` (`metric_code`),
  KEY `idx_group` (`metric_group`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='指标定义（全平台唯一口径）';

CREATE TABLE IF NOT EXISTS `dashboard_config` (
  `id`          BIGINT   NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT   NOT NULL,
  `dept_id`     BIGINT   NULL,
  `layout_json` JSON     NOT NULL COMMENT '卡片布局与指标选择',
  `is_default`  TINYINT  NOT NULL DEFAULT 0,
  `deleted`     TINYINT  NOT NULL DEFAULT 0,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仪表盘个性化配置';

CREATE TABLE IF NOT EXISTS `flow_forecast` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `dept_id`         BIGINT       NOT NULL,
  `metric_code`     VARCHAR(64)  NOT NULL COMMENT 'inflow/outflow/promotion_rate',
  `forecast_period` VARCHAR(16)  NOT NULL COMMENT '预测周期，如 2026-Q4',
  `forecast_value`  DECIMAL(10,2) NOT NULL DEFAULT 0,
  `lower_bound`     DECIMAL(10,2) NULL,
  `upper_bound`     DECIMAL(10,2) NULL,
  `actual_value`    DECIMAL(10,2) NULL COMMENT '回填实际值，用于校准',
  `mape`            DECIMAL(6,2) NULL COMMENT '预测误差（%）',
  `calc_date`       DATE         NOT NULL,
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dept_metric_period` (`dept_id`, `metric_code`, `forecast_period`),
  KEY `idx_calc_date` (`calc_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才流动趋势预测';

-- ---------- 报表 ----------
CREATE TABLE IF NOT EXISTS `report_template` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `template_name` VARCHAR(128) NOT NULL,
  `biz_module`    VARCHAR(32)  NOT NULL COMMENT 'archive/succession/training/promotion/analytics',
  `description`   VARCHAR(500) NULL,
  `config_json`   JSON         NULL COMMENT '图表类型、排序、筛选默认值',
  `schedule_cron` VARCHAR(64)  NULL COMMENT '定时生成表达式',
  `creator_id`    BIGINT       NULL,
  `status`        TINYINT      NOT NULL DEFAULT 1,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_module` (`biz_module`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报表模板';

CREATE TABLE IF NOT EXISTS `report_template_field` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `template_id` BIGINT      NOT NULL,
  `field_type`  VARCHAR(16) NOT NULL COMMENT 'DIMENSION/METRIC',
  `field_code`  VARCHAR(64) NOT NULL COMMENT '维度字段或 metric_code',
  `field_name`  VARCHAR(64) NOT NULL,
  `agg_type`    VARCHAR(16) NULL COMMENT 'SUM/AVG/COUNT/MAX',
  `sort_no`     INT         NOT NULL DEFAULT 0,
  `deleted`     TINYINT     NOT NULL DEFAULT 0,
  `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_template` (`template_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报表模板字段';

CREATE TABLE IF NOT EXISTS `report_instance` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `template_id`   BIGINT       NOT NULL,
  `template_name` VARCHAR(128) NULL,
  `params_json`   JSON         NULL COMMENT '生成时参数',
  `file_path`     VARCHAR(500) NULL,
  `file_format`   VARCHAR(16)  NOT NULL DEFAULT 'PDF' COMMENT 'PDF/EXCEL/HTML',
  `status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '0生成中 1成功 2失败',
  `error_msg`     VARCHAR(1000) NULL,
  `creator_id`    BIGINT       NULL,
  `dept_id`       BIGINT       NULL,
  `generate_time` DATETIME     NULL,
  `cost_ms`       INT          NULL,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_template` (`template_id`),
  KEY `idx_creator` (`creator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报表生成实例';

-- ---------- 模型日志 ----------
CREATE TABLE IF NOT EXISTS `ai_model_log` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `model_code`   VARCHAR(64)  NOT NULL COMMENT 'potential/churn/match',
  `model_name`   VARCHAR(64)  NOT NULL,
  `train_type`   VARCHAR(32)  NOT NULL COMMENT 'TRAIN/RETRAIN/EVAL',
  `train_params` JSON         NULL COMMENT '超参数与特征集',
  `accuracy`     DECIMAL(6,2) NULL COMMENT '准确率/AUC 等核心指标',
  `dataset_size` INT          NULL,
  `version`      VARCHAR(16)  NOT NULL COMMENT '迭代版本 v1/v2',
  `train_time`   DATETIME     NOT NULL,
  `operator`     VARCHAR(32)  NULL,
  `remark`       VARCHAR(500) NULL,
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_model_time` (`model_code`, `train_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 模型训练与迭代日志（只增不改）';

-- ---------- Agent 运行时 ----------
CREATE TABLE IF NOT EXISTS `ai_agent_session` (
  `id`            BIGINT      NOT NULL AUTO_INCREMENT,
  `session_id`    VARCHAR(64) NOT NULL COMMENT '前端生成的会话ID',
  `user_id`       BIGINT      NULL,
  `dept_id`       BIGINT      NULL,
  `agent_key`     VARCHAR(32) NOT NULL DEFAULT 'supervisor',
  `title`         VARCHAR(128) NULL COMMENT '首条消息摘要',
  `message_count` INT         NOT NULL DEFAULT 0,
  `token_used`    INT         NOT NULL DEFAULT 0,
  `status`        TINYINT     NOT NULL DEFAULT 1,
  `deleted`       TINYINT     NOT NULL DEFAULT 0,
  `create_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session` (`session_id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent 会话';

CREATE TABLE IF NOT EXISTS `ai_agent_message` (
  `id`          BIGINT   NOT NULL AUTO_INCREMENT,
  `session_id`  VARCHAR(64) NOT NULL,
  `role`        VARCHAR(16) NOT NULL COMMENT 'user/assistant/tool/system',
  `agent_key`   VARCHAR(32) NULL,
  `content`     TEXT     NULL,
  `tool_calls`  JSON     NULL COMMENT '本轮工具调用明细',
  `tokens`      INT      NOT NULL DEFAULT 0,
  `cost_ms`     INT      NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_session_time` (`session_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent 消息（只增不改）';

CREATE TABLE IF NOT EXISTS `ai_tool_call_log` (
  `id`             BIGINT        NOT NULL AUTO_INCREMENT,
  `session_id`     VARCHAR(64)   NULL,
  `agent_key`      VARCHAR(32)   NULL,
  `tool_name`      VARCHAR(64)   NOT NULL,
  `args`           JSON          NULL,
  `result_summary` VARCHAR(1000) NULL COMMENT '结果摘要，用于溯源展示',
  `success`        TINYINT       NOT NULL DEFAULT 1,
  `error_msg`      VARCHAR(500)  NULL,
  `cost_ms`        INT           NULL,
  `user_id`        BIGINT        NULL,
  `dept_id`        BIGINT        NULL,
  `adopted`        TINYINT       NOT NULL DEFAULT 0 COMMENT '1 表示结论被人工采纳',
  `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_session` (`session_id`),
  KEY `idx_tool` (`tool_name`),
  KEY `idx_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工具调用日志（结论溯源依据）';

CREATE TABLE IF NOT EXISTS `ai_knowledge_doc` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `kb_code`       VARCHAR(32)  NOT NULL COMMENT 'policy/course/promotion_case/position',
  `doc_title`     VARCHAR(255) NOT NULL,
  `doc_type`      VARCHAR(16)  NOT NULL DEFAULT 'TEXT' COMMENT 'TEXT/PDF/DOCX',
  `source_table`  VARCHAR(64)  NULL COMMENT '原始数据表',
  `source_id`     BIGINT       NULL,
  `content`       MEDIUMTEXT   NULL COMMENT '分块前全文',
  `chunk_count`   INT          NOT NULL DEFAULT 0,
  `vector_status` TINYINT      NOT NULL DEFAULT 0 COMMENT '0待向量化 1已完成 2失败',
  `version`       VARCHAR(16)  NOT NULL DEFAULT 'v1',
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_kb` (`kb_code`),
  KEY `idx_vector` (`vector_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='RAG 知识库文档';
