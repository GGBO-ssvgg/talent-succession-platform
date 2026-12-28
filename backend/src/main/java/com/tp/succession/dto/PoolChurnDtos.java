package com.tp.succession.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class PoolChurnDtos {

    private PoolChurnDtos() {
    }

    // ---------- 人才池 ----------

    public record PoolConfigVO(
            Long id,
            Long deptId,
            String deptName,
            String positionLevel,
            BigDecimal turnoverRate,
            BigDecimal growthRate,
            BigDecimal reserveRatio,
            Integer minCapacity,
            Integer currentNum,
            Integer demandNum,
            Integer gapNum
    ) {
    }

    public record PoolConfigSaveRequest(
            @NotNull(message = "部门不能为空") Long deptId,
            @NotBlank(message = "层级不能为空") String positionLevel,
            @NotNull(message = "流动率不能为空") @DecimalMin("0") BigDecimal turnoverRate,
            @NotNull(message = "增长率不能为空") @DecimalMin("0") BigDecimal growthRate,
            @NotNull(message = "储备比不能为空") @DecimalMin("0") BigDecimal reserveRatio,
            Integer minCapacity
    ) {
    }

    public record PoolCalcVO(
            Long deptId,
            String deptName,
            String positionLevel,
            Integer currentNum,
            Integer demandNum,
            Integer gapNum,
            LocalDate calcDate
    ) {
    }

    public record PoolCalcResult(int rows, int totalGap, String message) {
    }

    /**
     * 分层人才池成员。
     *
     * {@code poolLayer} 取 HIGH / MID / BASE，由员工当前岗位层级映射而来：
     * M3/M4 → HIGH（高层后备）、M2/P5/P6 → MID（中层骨干）、P3/P4 → BASE（基层储备）。
     * {@code successionTag} 描述该员工与关键岗位候选池的关系，空串表示未进任何候选池。
     */
    public record PoolMemberVO(
            Long employeeId,
            String employeeName,
            Long deptId,
            String deptName,
            String positionName,
            String positionLevel,
            String poolLayer,
            String perfRating,
            BigDecimal perfScore,
            BigDecimal potentialScore,
            String potentialLevel,
            BigDecimal workYears,
            int skillCount,
            String reason,
            String successionTag
    ) {
    }

    // ---------- 流失预警 ----------

    public record RuleCondition(String field, String op, String value) {
    }

    public record ChurnRuleVO(
            Long id,
            String ruleName,
            List<RuleCondition> conditions,
            BigDecimal riskScore,
            Integer warningLevel,
            Integer enabled,
            String notifyTo
    ) {
    }

    public record ChurnRuleSaveRequest(
            @NotBlank(message = "规则名称不能为空") String ruleName,
            @NotNull(message = "规则条件不能为空") List<RuleCondition> conditions,
            @NotNull(message = "风险分不能为空") BigDecimal riskScore,
            @NotNull(message = "预警等级不能为空") Integer warningLevel,
            Integer enabled,
            String notifyTo
    ) {
    }

    public record ChurnWarningVO(
            Long id,
            Long employeeId,
            String employeeName,
            String deptName,
            String positionName,
            BigDecimal riskScore,
            Integer warningLevel,
            String triggerDesc,
            LocalDateTime warningTime,
            Integer handleStatus,
            String handlerName,
            LocalDateTime handleTime
    ) {
    }

    public record HandleRequest(
            @NotNull(message = "处理结果不能为空") Integer status,
            String remark
    ) {
    }

    public record ScanResult(int scanned, int created, int skipped, String message) {
    }

    public record WarningLogVO(Long id, String action, String remark, Long operatorId, LocalDateTime createTime) {
    }
}
