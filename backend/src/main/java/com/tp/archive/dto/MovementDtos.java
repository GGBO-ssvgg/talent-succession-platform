package com.tp.archive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 异动单请求与视图。 */
public final class MovementDtos {

    private MovementDtos() {
    }

    @Data
    public static class MovementQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        /** 异动单号或员工姓名 */
        private String keyword;
        private String movementType;
        private Integer status;
        private Long deptId;
    }

    public record MovementSaveRequest(
            @NotNull Long employeeId,
            @NotBlank String movementType,
            Long toDeptId,
            Long toPositionId,
            String toGradeCode,
            @NotNull LocalDate effectiveDate,
            String reason,
            String remark
    ) {
    }

    public record MovementVO(
            Long id,
            String movementNo,
            Long employeeId,
            String employeeName,
            String movementType,
            String fromDeptName,
            String toDeptName,
            String fromPositionName,
            String toPositionName,
            String fromGradeCode,
            String toGradeCode,
            LocalDate effectiveDate,
            String reason,
            Integer status,
            LocalDateTime approveTime,
            LocalDateTime createTime
    ) {
    }
}
