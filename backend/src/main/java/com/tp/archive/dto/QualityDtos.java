package com.tp.archive.dto;

import java.time.LocalDateTime;

/** 数据质量中心返回结构。 */
public final class QualityDtos {

    private QualityDtos() {
    }

    public record IssueVO(
            Long id,
            Long ruleId,
            String ruleCode,
            String ruleName,
            Long deptId,
            String deptName,
            Long employeeId,
            String employeeName,
            String targetTable,
            Long targetId,
            String fieldName,
            String issueDesc,
            Integer severity,
            Integer status,
            LocalDateTime fixTime,
            String scanBatch,
            LocalDateTime createTime
    ) {
    }

    public record QualitySummary(
            int score,
            long total,
            long open,
            long fixed,
            long ignored,
            long severe,
            long warning,
            long info
    ) {
    }

    public record ScanResult(String batch, int rules, int created, int skipped) {
    }
}
