package com.tp.succession.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 关键岗位风险清单导出行模型。
 */
@Data
@ColumnWidth(18)
public class RiskExcelRow {

    @ExcelProperty("关键岗位")
    @ColumnWidth(22)
    private String positionName;

    @ExcelProperty("部门")
    private String deptName;

    @ExcelProperty("风险等级")
    @ColumnWidth(10)
    private String riskLevel;

    @ExcelProperty("空缺风险")
    private BigDecimal vacancyRisk;

    @ExcelProperty("储备风险")
    private BigDecimal reserveRisk;

    @ExcelProperty("风险描述")
    @ColumnWidth(42)
    private String riskDesc;

    @ExcelProperty("影响范围")
    @ColumnWidth(30)
    private String impactScope;

    @ExcelProperty("评估日期")
    @ColumnWidth(14)
    private LocalDate assessDate;
}
