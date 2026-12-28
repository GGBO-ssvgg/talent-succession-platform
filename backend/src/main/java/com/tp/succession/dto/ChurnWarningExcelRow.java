package com.tp.succession.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 流失预警清单导出行模型。
 * 字段与 ChurnWarningVO 一一对应，仅把等级与处置状态转成中文标签。
 */
@Data
@ColumnWidth(16)
public class ChurnWarningExcelRow {

    @ExcelProperty("员工")
    @ColumnWidth(12)
    private String employeeName;

    @ExcelProperty("部门")
    @ColumnWidth(14)
    private String deptName;

    @ExcelProperty("岗位")
    @ColumnWidth(20)
    private String positionName;

    @ExcelProperty("风险分")
    @ColumnWidth(10)
    private BigDecimal riskScore;

    @ExcelProperty("预警等级")
    @ColumnWidth(10)
    private String warningLevel;

    @ExcelProperty("命中依据")
    @ColumnWidth(52)
    private String triggerDesc;

    @ExcelProperty("预警时间")
    @ColumnWidth(20)
    private LocalDateTime warningTime;

    @ExcelProperty("处置状态")
    @ColumnWidth(10)
    private String handleStatus;

    @ExcelProperty("处置人")
    @ColumnWidth(12)
    private String handlerName;

    @ExcelProperty("处置时间")
    @ColumnWidth(20)
    private LocalDateTime handleTime;
}
