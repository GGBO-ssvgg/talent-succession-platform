package com.tp.succession.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** S2 梯队与风险：人才池、继任供给预测、空缺模拟、流失分析。 */
public final class SuccessionS2Dtos {

    private SuccessionS2Dtos() {
    }

    // ---------------- 人才池 ----------------

    @Data
    public static class PoolMemberQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String keyword;
        private String readiness;
        private Integer status;
    }

    public record PoolSaveRequest(
            @NotBlank String poolCode,
            @NotBlank String poolName,
            @NotBlank String poolType,
            String description,
            String criteriaDesc,
            Integer targetSize,
            Integer status
    ) {
    }

    public record PoolVO(
            Long id,
            String poolCode,
            String poolName,
            String poolType,
            String description,
            String criteriaDesc,
            Integer targetSize,
            Integer memberCount,
            Long ownerId,
            Integer status
    ) {
    }

    public record PoolDetailVO(
            PoolVO pool,
            long memberCount,
            BigDecimal avgPotential,
            BigDecimal avgPerformance,
            long immediateCount,
            long oneYearCount,
            long twoYearCount
    ) {
    }

    public record PoolMemberVO(
            Long id,
            Long poolId,
            Long employeeId,
            String employeeNo,
            String employeeName,
            Long deptId,
            String deptName,
            String positionName,
            String source,
            BigDecimal matchScore,
            BigDecimal potentialScore,
            BigDecimal performanceScore,
            String readiness,
            String inReason,
            LocalDate inDate,
            Integer status,
            LocalDate outDate,
            String outReason
    ) {
    }

    public record MemberAddRequest(@NotNull Long employeeId, String inReason) {
    }

    public record PoolCalcResult(int added, int total, String message) {
    }

    // ---------------- 继任供给与空缺模拟 ----------------

    public record SupplyRow(
            Long keyPositionId,
            Long positionId,
            String positionName,
            Long deptId,
            String deptName,
            Integer criticalLevel,
            Integer minReserve,
            long immediateCount,
            long oneYearCount,
            long twoYearCount,
            BigDecimal expectedSupply,
            BigDecimal coverage,
            BigDecimal gap,
            String incumbentName,
            BigDecimal incumbentRisk
    ) {
    }

    public record VacancyRequest(Long keyPositionId, String scenario) {
    }

    public record VacancyVO(
            Long id,
            String simulationNo,
            Long keyPositionId,
            Long positionId,
            String positionName,
            Long deptId,
            String deptName,
            Integer criticalLevel,
            String incumbentName,
            BigDecimal incumbentRisk,
            BigDecimal uniquenessScore,
            BigDecimal reserveGapScore,
            BigDecimal impactScore,
            Integer impactLevel,
            String scenario,
            LocalDate simulateDate,
            String affectedDesc,
            String suggestion
    ) {
    }

    // ---------------- 流失分析 ----------------

    public record ChurnFactorVO(
            Long id,
            String factorCode,
            String factorName,
            String factorType,
            BigDecimal weight,
            BigDecimal avgScore,
            BigDecimal contribution,
            String calcRule,
            String description
    ) {
    }

    public record DistributionItem(
            String name,
            long count,
            BigDecimal ratio,
            BigDecimal avgRisk
    ) {
    }

    public record TrendPoint(
            String period,
            long warningCount,
            long churnCount,
            BigDecimal avgRisk,
            BigDecimal riskIndex
    ) {
    }

    public record DeptRiskRow(
            Long deptId,
            String deptName,
            Integer employeeCount,
            BigDecimal avgRisk,
            Integer highCount,
            Integer warningCount,
            Integer churnCount,
            BigDecimal riskIndex,
            Integer period
    ) {
    }

    public record ModelRow(
            Long employeeId,
            String employeeName,
            String deptName,
            String positionName,
            BigDecimal ruleScore,
            BigDecimal modelScore,
            Integer riskLevel,
            String topFactor
    ) {
    }

    public record ChurnAnalysisVO(
            long warningCount,
            long highCount,
            long midCount,
            long lowCount,
            BigDecimal avgRisk,
            long openCount,
            long modelHighCount,
            List<DistributionItem> deptDist,
            List<DistributionItem> tenureDist,
            List<DistributionItem> performanceDist,
            List<DistributionItem> positionDist,
            List<ChurnFactorVO> factors,
            List<TrendPoint> trend,
            List<DeptRiskRow> deptRisks,
            List<ModelRow> modelRows,
            LocalDateTime generatedAt
    ) {
    }
}
