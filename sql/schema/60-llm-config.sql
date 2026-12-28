-- 大模型接入方案：支持多套并存，前端「模型配置」弹窗维护，is_active=1 为当前生效方案。
-- Agent 服务每次对话前拉取生效方案，因此切换方案无需重启任何服务。
CREATE TABLE IF NOT EXISTS `llm_config` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `provider_name` VARCHAR(64)  NOT NULL COMMENT '方案名，如DeepSeek / 通义千问 / 本地Ollama',
  `base_url`      VARCHAR(255) NOT NULL COMMENT 'OpenAI 兼容接口根地址，如 https://api.deepseek.com/v1',
  `api_key`       VARCHAR(255) NOT NULL COMMENT '接口密钥，列表接口只返回脱敏值',
  `model_name`    VARCHAR(128) NOT NULL COMMENT '日常问答模型',
  `model_heavy`   VARCHAR(128)  NULL COMMENT '复杂任务模型，可空表示与 model_name 相同',
  `timeout_sec`   INT          NOT NULL DEFAULT 30,
  `is_active`     TINYINT      NOT NULL DEFAULT 0 COMMENT '1 表示当前生效，同一时间只允许一条为 1',
  `remark`        VARCHAR(255)  NULL,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='大模型接入方案配置';
