package com.tp.archive.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public final class PotentialDtos {

    private PotentialDtos() {
    }

    public record IndicatorVO(Long id, String code, String name, BigDecimal weight) {
    }

    public record IndicatorScore(
            String code,
            String name,
            BigDecimal weight,
            BigDecimal value,
            BigDecimal contribution,
            boolean auto
    ) {
    }

    public record AssessmentVO(
            Long id,
            Integer assessYear,
            BigDecimal totalScore,
            String level,
            String modelVersion,
            List<IndicatorScore> indicators
    ) {
    }

    public record AssessRequest(
            @NotNull(message = "评估年份不能为空") Integer assessYear,
            /** 指标编码 -> 0~100 分值；绩效趋势与技能广度留空则自动计算 */
            Map<String, BigDecimal> values
    ) {
    }
}
