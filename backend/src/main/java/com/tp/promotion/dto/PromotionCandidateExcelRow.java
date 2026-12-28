package com.tp.promotion.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 晋升候选名单导出行模型。
 */
@Data
@ColumnWidth(16)
public class PromotionCandidateExcelRow {

    @ExcelProperty("姓名")
    private String name;

    @ExcelProperty("部门")
    private String deptName;

    @ExcelProperty("现任岗位")
    @ColumnWidth(20)
    private String positionName;

    @ExcelProperty("综合分")
    private BigDecimal comprehensiveScore;

    @ExcelProperty("绩效")
    private BigDecimal perfScore;

    @ExcelProperty("潜力")
    private BigDecimal potentialScore;

    @ExcelProperty("技能匹配")
    private BigDecimal skillMatch;

    @ExcelProperty("工龄")
    private BigDecimal workYears;

    @ExcelProperty("是否达标")
    @ColumnWidth(10)
    private String qualified;

    @ExcelProperty("未通过原因")
    @ColumnWidth(40)
    private String failReasons;
}
