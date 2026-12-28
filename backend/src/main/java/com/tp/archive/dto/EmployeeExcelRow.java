package com.tp.archive.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

/**
 * Excel 行模型。全部用 String 接收，由业务层统一解析与报错，
 * 避免 EasyExcel 转换异常导致整行信息丢失。
 */
@Data
@ColumnWidth(16)
public class EmployeeExcelRow {

    @ExcelProperty("工号")
    private String employeeNo;

    @ExcelProperty("姓名")
    private String name;

    @ExcelProperty("性别")
    private String gender;

    @ExcelProperty("部门")
    private String deptName;

    @ExcelProperty("岗位")
    private String positionName;

    @ExcelProperty("入职日期")
    private String hireDate;

    @ExcelProperty("学历")
    private String education;

    @ExcelProperty("工龄")
    private String workYears;

    @ExcelProperty("手机号")
    private String phone;

    @ExcelProperty("邮箱")
    private String email;

    @ExcelProperty("状态")
    private String status;
}
