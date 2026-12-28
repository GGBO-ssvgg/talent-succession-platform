package com.tp.succession.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 继任候选名单导出行模型。
 * 字段与 CandidateVO 一一对应，仅把就绪度转成中文标签。
 */
@Data
@ColumnWidth(16)
public class SuccessionCandidateExcelRow {

    @ExcelProperty("排名")
    @ColumnWidth(8)
    private Integer rankNo;

    @ExcelProperty("候选人")
    private String name;

    @ExcelProperty("部门")
    private String deptName;

    @ExcelProperty("现任岗位")
    @ColumnWidth(20)
    private String positionName;

    @ExcelProperty("技能匹配")
    private BigDecimal matchScore;

    @ExcelProperty("绩效")
    private BigDecimal perfScore;

    @ExcelProperty("潜力")
    private BigDecimal potentialScore;

    @ExcelProperty("总分")
    private BigDecimal totalScore;

    @ExcelProperty("就绪度")
    private String readiness;

    @ExcelProperty("状态")
    @ColumnWidth(10)
    private String status;

    @ExcelProperty("评估依据")
    @ColumnWidth(46)
    private String reason;
}
