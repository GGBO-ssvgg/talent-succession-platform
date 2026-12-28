package com.tp.succession.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.time.LocalDate;

/**
 * 人才池容量测算结果导出行模型。
 * 缺口为正表示缺人、为负表示冗余，导出时用文字标注，避免负数被当成错误。
 */
@Data
@ColumnWidth(16)
public class PoolCalcExcelRow {

    @ExcelProperty("部门")
    @ColumnWidth(16)
    private String deptName;

    @ExcelProperty("层级")
    @ColumnWidth(12)
    private String positionLevel;

    @ExcelProperty("现有人数")
    @ColumnWidth(10)
    private Integer currentNum;

    @ExcelProperty("需求人数")
    @ColumnWidth(10)
    private Integer demandNum;

    @ExcelProperty("缺口")
    @ColumnWidth(10)
    private Integer gapNum;

    @ExcelProperty("缺口说明")
    @ColumnWidth(14)
    private String gapDesc;

    @ExcelProperty("测算日期")
    @ColumnWidth(14)
    private LocalDate calcDate;
}
