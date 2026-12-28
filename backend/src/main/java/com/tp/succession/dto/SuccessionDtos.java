package com.tp.succession.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class SuccessionDtos {

    private SuccessionDtos() {
    }

    public record KeyPositionVO(
            Long id,
            Long positionId,
            String positionName,
            String positionLevel,
            Long deptId,
            String deptName,
            Long incumbentId,
            String incumbentName,
            Integer criticalLevel,
            Integer minReserve,
            String impactDesc,
            // 在池候选数（status=1，不含已确认与淘汰）
            Integer candidateCount,
            // 已确认接班人（status=2）
            Integer confirmedCount,
            // 已淘汰（status=3）
            Integer rejectedCount,
            BigDecimal bestScore,
            Integer riskLevel
    ) {
    }

    public record KeyPositionSaveRequest(
            @NotNull(message = "岗位不能为空") Long positionId,
            @NotNull(message = "关键度不能为空") @Min(1) @Max(3) Integer criticalLevel,
            Integer minReserve,
            String impactDesc
    ) {
    }

    public record CompetencyVO(Long id, Long skillId, String skillName, Integer requiredLevel, BigDecimal weight) {
    }

    public record CompetencyItem(
            @NotNull(message = "技能不能为空") Long skillId,
            @NotNull(message = "要求等级不能为空") @Min(1) @Max(5) Integer requiredLevel,
            BigDecimal weight
    ) {
    }

    public record CandidateVO(
            Long candidateId,
            String name,
            String deptName,
            String positionName,
            BigDecimal matchScore,
            BigDecimal perfScore,
            BigDecimal potentialScore,
            BigDecimal totalScore,
            String readiness,
            Integer rankNo,
            String reason,
            Integer status
    ) {
    }

    public record RiskVO(
            Long id,
            Long keyPositionId,
            String positionName,
            String deptName,
            Integer riskLevel,
            BigDecimal vacancyRisk,
            BigDecimal reserveRisk,
            String riskDesc,
            String impactScope,
            LocalDate assessDate
    ) {
    }

    public record GenerateResult(int candidateCount, BigDecimal bestScore, String message,
                                 int keptConfirmed, int keptRejected) {
    }

    /** 候选状态流转：1 恢复候选 / 2 确认接班 / 3 淘汰。淘汰必须写原因。 */
    public record CandidateStatusRequest(
            @NotNull(message = "目标状态不能为空") @Min(1) @Max(3) Integer status,
            String remark
    ) {
    }

    public record CandidateLogVO(
            Long id,
            String action,
            Integer fromStatus,
            Integer toStatus,
            String remark,
            Long operatorId,
            LocalDateTime createTime
    ) {
    }

    public record RiskAssessResult(Integer riskLevel, BigDecimal vacancyRisk, BigDecimal reserveRisk,
                                   String riskDesc, String impactScope) {
    }

    public record CompetencySaveRequest(List<CompetencyItem> items) {
    }

}
