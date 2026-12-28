package com.tp.analytics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record DeptStat(
            Long deptId,
            String deptName,
            int headcount,
            BigDecimal avgPerf,
            BigDecimal avgPotential,
            int warningCount,
            int keyPositions
    ) {
    }

    public record RiskDist(int level, String label, int count) {
    }

    public record OverviewVO(
            Map<String, Object> metrics,
            List<DeptStat> deptCompare,
            List<RiskDist> riskDist
    ) {
    }

    public record ForecastPoint(
            String metricCode,
            String period,
            BigDecimal value,
            BigDecimal lower,
            BigDecimal upper,
            boolean forecast
    ) {
    }

    public record ForecastRequest(Long deptId) {
    }

    public record ModelLogVO(
            Long id,
            String modelCode,
            String modelName,
            String trainType,
            String trainParams,
            BigDecimal accuracy,
            Integer datasetSize,
            String version,
            LocalDateTime trainTime,
            String operator,
            String remark
    ) {
    }

    public record ModelLogSaveRequest(
            @NotBlank(message = "模型编码不能为空") String modelCode,
            @NotBlank(message = "模型名称不能为空") String modelName,
            String trainType,
            String trainParams,
            BigDecimal accuracy,
            Integer datasetSize,
            @NotBlank(message = "版本不能为空") String version,
            String remark
    ) {
    }

    public record ReportTemplateVO(
            Long id,
            String templateName,
            String bizModule,
            String description,
            String configJson,
            Integer status
    ) {
    }

    public record ReportTemplateSaveRequest(
            @NotBlank(message = "模板名称不能为空") String templateName,
            @NotBlank(message = "业务模块不能为空") String bizModule,
            String description,
            String configJson
    ) {
    }

    public record ReportGenerateRequest(
            @NotNull(message = "模板不能为空") Long templateId,
            String reportName
    ) {
    }

    public record ReportInstanceVO(
            Long id,
            String templateName,
            String fileFormat,
            Integer status,
            String errorMsg,
            LocalDateTime generateTime,
            Integer costMs
    ) {
    }
}
