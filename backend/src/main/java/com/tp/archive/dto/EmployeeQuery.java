package com.tp.archive.dto;

import lombok.Data;

@Data
public class EmployeeQuery {

    private long pageNo = 1;

    private long pageSize = 20;

    /** 姓名或工号模糊匹配 */
    private String keyword;

    private Long deptId;

    private Long positionId;

    private Integer status;

    /** 工龄下限（年），含 */
    private Double workYearsMin;

    /** 工龄上限（年），含 */
    private Double workYearsMax;
}
