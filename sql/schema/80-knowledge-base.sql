-- 知识库（RAG）：文档原文 + 切分块 + 向量。
-- 分工：Java 侧只负责存取，切分与向量化由 Agent 服务完成（切分逻辑在 app/rag/chunking.py）。
-- 状态流转：0 待向量化 → 1 已就绪 / 2 失败（失败原因写 error_msg，可重新提交）。
CREATE TABLE IF NOT EXISTS `kb_document` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `title`       VARCHAR(200) NOT NULL COMMENT '文档标题，回答引用时展示',
  `source`      VARCHAR(255)  NULL COMMENT '来源说明，如原始文件名',
  `content`     LONGTEXT     NOT NULL COMMENT '文档原文（纯文本/Markdown）',
  `chunk_count` INT          NOT NULL DEFAULT 0 COMMENT '切分块数，向量化完成后回填',
  `status`      TINYINT      NOT NULL DEFAULT 0 COMMENT '0待向量化 1已就绪 2失败',
  `error_msg`   VARCHAR(500)  NULL COMMENT '向量化失败原因',
  `uploader_id` BIGINT        NULL COMMENT '上传人 sys_user.id',
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_status` (`status`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库文档';

CREATE TABLE IF NOT EXISTS `kb_chunk` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `doc_id`      BIGINT       NOT NULL,
  `chunk_index` INT          NOT NULL COMMENT '文档内序号，从 0 开始',
  `heading`     VARCHAR(200)  NULL COMMENT '所属标题，用于引用定位',
  `text`        TEXT         NOT NULL COMMENT '切分后的文本块',
  `vector`      LONGTEXT     NOT NULL COMMENT '向量 JSON 数组，维度由 embedding 模型决定',
  `dim`         INT          NOT NULL DEFAULT 0 COMMENT '向量维度，便于校验模型是否被换过',
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_doc` (`doc_id`, `chunk_index`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库切分块与向量';

-- 权限码：kb:read 供检索与查看，kb:manage 供上传与删除。
INSERT IGNORE INTO `sys_permission` (`perm_code`, `perm_name`, `module`, `perm_type`, `sort_no`) VALUES
  ('kb:read',   '知识库查看', 'system', 3, 90),
  ('kb:manage', '知识库管理', 'system', 3, 91);

-- 管理员：全部权限（含新增的两条）
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 1, id FROM `sys_permission` WHERE `perm_code` IN ('kb:read', 'kb:manage');

-- 部门主管：只读
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 2, id FROM `sys_permission` WHERE `perm_code` IN ('kb:read');

-- 普通员工：只读（知识库是公司制度类信息，不涉个人数据）
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`)
SELECT 3, id FROM `sys_permission` WHERE `perm_code` IN ('kb:read');
