package com.tp.analytics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** S2 分析平台：五类专题看板、报表订阅。 */
public final class AnalyticsS2Dtos {

    private AnalyticsS2Dtos() {
    }

    public record Kpi(String code, String label, String unit, BigDecimal value, String hint) {
    }

    public record Distribution(String name, long count, BigDecimal ratio) {
    }

    public record YearPoint(Integer year, long inflow, long outflow) {
    }

    // ---------------- 人力资本 ----------------

    public record DeptCapitalRow(
            Long deptId,
            String deptName,
            int headcount,
            BigDecimal avgPerf,
            BigDecimal avgPotential,
            int keyPositions,
            BigDecimal keyCoverage,
            int warningCount
    ) {
    }

    public record CapitalVO(
            List<Kpi> kpis,
            List<Distribution> education,
            List<Distribution> age,
            List<Distribution> tenure,
            List<Distribution> level,
            List<YearPoint> flowTrend,
            List<DeptCapitalRow> deptRows
    ) {
    }

    // ---------------- 人才流动 ----------------

    public record FlowDeptRow(
            Long deptId,
            String deptName,
            int headcount,
            long inflow,
            long outflow,
            long net,
            long internalMove,
            BigDecimal churnRate
    ) {
    }

    public record MovementRow(
            String movementNo,
            String employeeName,
            String movementType,
            String fromDeptName,
            String toDeptName,
            LocalDate effectiveDate,
            Integer status
    ) {
    }

    public record MonthFlow(int month, long inflow, long outflow) {
    }

    public record PositionFlowRow(String positionName, long inflow, long outflow) {
    }

    public record FlowVO(
            List<Kpi> kpis,
            List<YearPoint> trend,
            List<MonthFlow> monthlyFlow,
            List<PositionFlowRow> positionFlow,
            List<FlowDeptRow> deptRows,
            List<Distribution> movementTypes,
            List<MovementRow> recentMovements
    ) {
    }

    // ---------------- 梯队健康 ----------------

    public record PositionReadiness(
            String positionName,
            String deptName,
            long immediate,
            long oneYear,
            long twoYear
    ) {
    }

    public record SuccessionDeptRow(
            Long deptId,
            String deptName,
            int keyPositions,
            int covered,
            int sufficient,
            BigDecimal coverageRate,
            int highRisk
    ) {
    }

    public record GapRow(
            String positionName,
            String deptName,
            int minReserve,
            long immediate,
            long oneYear,
            long twoYear,
            BigDecimal expected,
            BigDecimal coverage,
            Integer riskLevel
    ) {
    }

    public record SuccessionVO(
            List<Kpi> kpis,
            List<PositionReadiness> positionReadiness,
            List<SuccessionDeptRow> deptRows,
            List<GapRow> gaps
    ) {
    }

    // ---------------- 培训效能 ----------------

    public record TrainingProgramRow(
            Long programId,
            String programName,
            String deptName,
            Integer status,
            int enrolled,
            int completed,
            BigDecimal attendanceRate,
            BigDecimal avgL1,
            BigDecimal avgL2,
            BigDecimal avgL3,
            BigDecimal avgL4,
            BigDecimal avgRoi,
            BigDecimal actualCostPerPerson,
            BigDecimal budgetCostPerPerson,
            LocalDate startDate,
            LocalDate endDate,
            Integer targetNum,
            BigDecimal budget,
            BigDecimal actualCost,
            int evalCount
    ) {
    }

    /** 学分来源：credit 为学分数值合计，ratio 为占年度总学分比例。 */
    public record CreditSource(
            String name,
            BigDecimal credit,
            BigDecimal ratio
    ) {
    }

    /** 月度培训完成人次，month 形如 2026-03。 */
    public record MonthlyPoint(
            String month,
            int completed
    ) {
    }

    public record DeptOption(
            Long id,
            String name
    ) {
    }

    public record TrainingVO(
            List<Kpi> kpis,
            List<TrainingProgramRow> programs,
            List<CreditSource> creditDist,
            List<MonthlyPoint> monthlyTrend,
            List<DeptOption> deptOptions,
            int creditYear,
            List<Integer> creditYears,
            int roiSample,
            String asOf
    ) {
    }

    // ---------------- 晋升效能 ----------------

    public record PromotionPlanRow(
            Long planId,
            String planName,
            String positionName,
            int candidateCount,
            int qualifiedCount,
            BigDecimal qualifiedRate,
            BigDecimal avgScore
    ) {
    }

    public record PromotionReviewRow(
            Long reviewId,
            String reviewName,
            String deptName,
            Integer status,
            int candidateCount,
            int passedCount,
            int decidedCount,
            BigDecimal passRate
    ) {
    }

    public record CaseYearRow(Integer year, long promoted, long rejected) {
    }

    public record PromotionVO(
            List<Kpi> kpis,
            List<PromotionPlanRow> plans,
            List<PromotionReviewRow> reviews,
            List<CaseYearRow> caseTrend,
            List<DeptOption> deptOptions,
            List<Integer> caseYears,
            Integer caseYear,
            String asOf
    ) {
    }

    // ---------------- 报表订阅 ----------------

    public record ReportScheduleRequest(
            @NotBlank String scheduleName,
            @NotNull Long templateId,
            Long deptId,
            @NotBlank String cronExpr,
            String recipients,
            String fileFormat,
            Integer enabled
    ) {
    }

    public record ReportScheduleVO(
            Long id,
            String scheduleName,
            Long templateId,
            String templateName,
            Long deptId,
            String deptName,
            String cronExpr,
            String recipients,
            String fileFormat,
            Integer enabled,
            LocalDateTime lastRunTime,
            LocalDateTime nextRunTime
    ) {
    }
}
