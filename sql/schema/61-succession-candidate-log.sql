-- =============================================================
-- 梯队风险增量：继任候选状态流转流水（1 表）
-- 新增于 2026-11-02，用于候选「确认接班 / 淘汰 / 恢复」的人工结论留痕。
-- 按数据模型总览 §七：历史脚本不改，新增变更一律新建文件。
-- 已有库升级：docker exec -i tp-mysql mysql -uroot -p*** tp_dev < sql/schema/61-succession-candidate-log.sql
-- =============================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `succession_candidate_log` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `key_position_id` BIGINT       NOT NULL,
  `candidate_id`    BIGINT       NOT NULL COMMENT '候选人员工ID',
  `from_status`     TINYINT      NULL COMMENT '变更前状态：1候选 2已确认 3淘汰；首次操作时为 NULL',
  `to_status`       TINYINT      NOT NULL COMMENT '变更后状态',
  `action`          VARCHAR(32)  NOT NULL COMMENT '确认接班/取消确认/淘汰/恢复候选',
  `remark`          VARCHAR(500) NULL COMMENT '操作说明（淘汰必填）',
  `operator_id`     BIGINT       NULL,
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_position_candidate` (`key_position_id`, `candidate_id`),
  KEY `idx_position` (`key_position_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='继任候选状态流转流水（只增不改）';
