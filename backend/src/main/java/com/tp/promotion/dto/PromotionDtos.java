package com.tp.promotion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class PromotionDtos {

    private PromotionDtos() {
    }

    public record ConditionVO(
            Long id,
            String conditionItem,
            String operator,
            String thresholdValue,
            BigDecimal weight
    ) {
    }

    public record ConditionItem(
            @NotBlank(message = "条件项不能为空") String conditionItem,
            @NotBlank(message = "运算符不能为空") String operator,
            @NotBlank(message = "阈值不能为空") String thresholdValue,
            BigDecimal weight
    ) {
    }

    public record PlanVO(
            Long id,
            String planName,
            Long targetPositionId,
            String positionName,
            String description,
            List<ConditionVO> conditions,
            Integer candidateCount
    ) {
    }

    public record PlanSaveRequest(
            @NotBlank(message = "方案名称不能为空") String planName,
            @NotNull(message = "目标岗位不能为空") Long targetPositionId,
            String description,
            List<ConditionItem> conditions
    ) {
    }

    public record CandidateVO(
            Long employeeId,
            String name,
            String deptName,
            String positionName,
            BigDecimal comprehensiveScore,
            BigDecimal perfScore,
            BigDecimal potentialScore,
            BigDecimal skillMatch,
            BigDecimal workYears,
            Integer qualified,
            String failReasons
    ) {
    }

    public record FilterResult(int total, int qualified, String message, List<FunnelStage> funnel) {
    }

    public record FunnelStage(String name, int count) {
    }

    public record ConversionVO(
            int trainedTotal, int trainedQualified, BigDecimal trainedRate,
            int controlTotal, int controlQualified, BigDecimal controlRate,
            BigDecimal gain, List<DeptConversion> deptConversions
    ) {
    }

    public record DeptConversion(
            Long deptId, String deptName,
            int trainedTotal, int trainedQualified, BigDecimal trainedRate,
            int controlTotal, int controlQualified, BigDecimal controlRate,
            BigDecimal gain
    ) {
    }

    /** 效果敏感性热力图：参与率 × 通过率 → 提升值。 */
    public record SensitivityVO(
            String[] rateLabels,     // 参与率梯度标签
            String[] passLabels,     // 通过率梯度标签
            double[][] heatmap,      // heatmap[i][j] = 提升值
            BigDecimal bestValue,    // 最高提升值
            String bestCombo,        // 最高组合描述
            BigDecimal baseValue     // 当前配置的提升值
    ) {
    }

    public record CaseVO(
            Long id,
            Long targetPositionId,
            String positionName,
            String deptName,
            String candidateProfile,
            String decisionResult,
            Integer decisionYear,
            String reviewNote,
            String tags
    ) {
    }

    public record CaseSaveRequest(
            @NotNull(message = "目标岗位不能为空") Long targetPositionId,
            String candidateProfile,
            @NotBlank(message = "决策结果不能为空") String decisionResult,
            Integer decisionYear,
            String reviewNote,
            String tags
    ) {
    }

    public record SimulateRequest(
            @NotNull(message = "员工不能为空") Long employeeId,
            @NotNull(message = "目标岗位不能为空") Long targetPositionId,
            Long planId
    ) {
    }

    public record SimulateVO(
            Long employeeId,
            String name,
            Long targetPositionId,
            String positionName,
            BigDecimal fitScore,
            BigDecimal positionMatch,
            String riskDesc,
            String conclusion,
            LocalDateTime generateTime
    ) {
    }
}
