package com.tp.archive.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class PerformanceDtos {

    private PerformanceDtos() {
    }

    public record DimensionVO(Long id, String code, String name, BigDecimal weight) {
    }

    public record DimScoreVO(Long dimensionId, String dimensionName, BigDecimal weight, BigDecimal score) {
    }

    public record RecordVO(
            Long recordId,
            Integer perfYear,
            String perfPeriod,
            BigDecimal score,
            String rating,
            Integer rankInDept,
            String comment,
            List<DimScoreVO> dims
    ) {
    }

    public record DimScoreRequest(
            @NotNull(message = "维度不能为空") Long dimensionId,
            @NotNull(message = "维度得分不能为空")
            @DecimalMin(value = "0", message = "得分不能为负")
            @DecimalMax(value = "100", message = "得分不能超过 100") BigDecimal score
    ) {
    }

    public record SaveRequest(
            @NotNull(message = "绩效年份不能为空") Integer perfYear,
            String perfPeriod,
            @NotNull(message = "绩效总分不能为空")
            @DecimalMin(value = "0", message = "总分不能为负")
            @DecimalMax(value = "100", message = "总分不能超过 100") BigDecimal score,
            String rating,
            String comment,
            List<DimScoreRequest> dims
    ) {
    }
}
