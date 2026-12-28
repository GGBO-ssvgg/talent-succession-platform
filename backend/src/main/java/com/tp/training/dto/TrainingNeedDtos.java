package com.tp.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class TrainingNeedDtos {

    private TrainingNeedDtos() {
    }

    public record NeedVO(
            Long id,
            String needNo,
            String needTitle,
            String needType,
            Long deptId,
            String deptName,
            Long positionId,
            String positionName,
            Long employeeId,
            String employeeName,
            String source,
            Integer businessImpact,
            Integer coverageNum,
            Integer urgency,
            Integer costControl,
            BigDecimal priorityScore,
            String priorityLevel,
            Integer status,
            Long proposerId,
            String proposerName,
            String description,
            LocalDateTime createTime
    ) {
    }

    public record NeedSaveRequest(
            @NotBlank(message = "需求标题不能为空") String needTitle,
            String needType,
            @NotNull(message = "部门不能为空") Long deptId,
            Long positionId,
            Long employeeId,
            String source,
            Integer businessImpact,
            Integer coverageNum,
            Integer urgency,
            Integer costControl,
            String description
    ) {
    }

    public record NeedSummary(long total, long pending, long approved, long toProgram,
                              long rejected, BigDecimal avgScore) {
    }
}
