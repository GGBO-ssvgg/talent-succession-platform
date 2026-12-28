package com.tp.analytics.dto;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class MetricDtos {

    private MetricDtos() {
    }

    public record MetricVO(
            Long id,
            String metricCode,
            String metricName,
            String metricGroup,
            String unit,
            String formulaDesc,
            String sourceTables,
            Integer scopeType,
            Integer sortNo,
            Integer enabled,
            BigDecimal latestValue,
            String latestPeriod,
            LocalDateTime latestCalcTime,
            int snapshotCount,
            int lineageCount
    ) {
    }

    public record MetricSaveRequest(
            @NotBlank(message = "指标编码不能为空") String metricCode,
            @NotBlank(message = "指标名称不能为空") String metricName,
            @NotBlank(message = "指标分组不能为空") String metricGroup,
            String unit,
            String formulaDesc,
            String sourceTables,
            Integer scopeType,
            Integer sortNo,
            Integer enabled
    ) {
    }

    public record MetricSummary(
            int total,
            int enabled,
            int withSnapshot,
            int lineageCount,
            LocalDateTime lastCalcTime
    ) {
    }

    public record SnapshotVO(
            Long id,
            String period,
            Long deptId,
            BigDecimal metricValue,
            LocalDateTime calcTime,
            String sourceDesc
    ) {
    }

    public record CalcRequest(@NotBlank(message = "统计周期不能为空") String period) {
    }

    public record LineageVO(
            Long id,
            Integer seqNo,
            String sourceTable,
            String sourceField,
            String transformDesc
    ) {
    }

    public record LineageSaveRequest(
            Integer seqNo,
            @NotBlank(message = "来源表不能为空") String sourceTable,
            String sourceField,
            String transformDesc
    ) {
    }

    public record LineageBatchRequest(List<LineageSaveRequest> items) {
    }
}
