package com.tp.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 数值统计的公共实现：均值与百分比，避免各业务服务重复实现。
 */
public final class CalcUtil {

    private CalcUtil() {
    }

    /** 对非空数值求均值，保留 2 位小数；空集合返回 0。 */
    public static BigDecimal average(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }

    /** 百分比计算，默认保留 2 位小数。 */
    public static BigDecimal percent(long part, long total) {
        return percent(part, total, 2);
    }

    /** 百分比计算，分母非正时返回 0，结果按指定小数位四舍五入。 */
    public static BigDecimal percent(long part, long total, int scale) {
        if (total <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(part * 100.0 / total).setScale(scale, RoundingMode.HALF_UP);
    }
}
