package com.tp.archive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** S2 人才数据底座二期：岗位职级、绩效周期、人才盘点、导入批次。 */
public final class ArchiveS2Dtos {

    private ArchiveS2Dtos() {
    }

    // ---------------- 岗位与职级 ----------------

    @Data
    public static class PositionQuery {
        private Long deptId;
        private String keyword;
        private Integer isKey;
    }

    public record PositionRow(
            Long id,
            String positionCode,
            String positionName,
            Long deptId,
            String deptName,
            String positionLevel,
            Integer isKey,
            Integer headcount,
            long onboardCount,
            int gapNum,
            String description,
            Integer status
    ) {
    }

    public record JobFamilyRequest(
            @NotBlank String familyCode,
            @NotBlank String familyName,
            String description,
            Integer sortNo,
            Integer status
    ) {
    }

    public record JobGradeRequest(
            @NotBlank String gradeCode,
            @NotBlank String gradeName,
            Long jobFamilyId,
            @NotBlank String series,
            Integer levelNo,
            BigDecimal minSalary,
            BigDecimal maxSalary,
            String description,
            Integer status
    ) {
    }

    // ---------------- 绩效周期 ----------------

    @Data
    public static class GoalQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private Long cycleId;
        private Long deptId;
        private Long employeeId;
        private String keyword;
        private Integer status;
    }

    public record CycleSaveRequest(
            @NotBlank String cycleCode,
            @NotBlank String cycleName,
            String cycleType,
            @NotNull Integer year,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            Integer status,
            String remark
    ) {
    }

    public record GoalSaveRequest(
            @NotNull Long cycleId,
            @NotNull Long employeeId,
            @NotBlank String goalName,
            String goalType,
            BigDecimal weight,
            String targetValue,
            String unit,
            BigDecimal selfScore,
            BigDecimal leaderScore,
            BigDecimal finalScore,
            Integer status,
            String remark
    ) {
    }

    public record CalibrationSaveRequest(
            @NotNull Long cycleId,
            @NotNull Long employeeId,
            @NotNull BigDecimal afterScore,
            String adjustReason
    ) {
    }

    public record GoalVO(
            Long id,
            Long cycleId,
            String cycleName,
            Long employeeId,
            String employeeNo,
            String employeeName,
            Long deptId,
            String deptName,
            String goalName,
            String goalType,
            BigDecimal weight,
            String targetValue,
            String unit,
            BigDecimal selfScore,
            BigDecimal leaderScore,
            BigDecimal finalScore,
            Integer status,
            String remark
    ) {
    }

    public record CalibrationVO(
            Long id,
            Long cycleId,
            String cycleName,
            Long employeeId,
            String employeeName,
            Long deptId,
            String deptName,
            BigDecimal beforeScore,
            BigDecimal afterScore,
            String beforeRating,
            String afterRating,
            String adjustReason,
            LocalDateTime calibrateTime
    ) {
    }

    // ---------------- 人才盘点 ----------------

    @Data
    public static class ReviewQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String keyword;
        private String period;
        private Integer status;
    }

    @Data
    public static class ReviewItemQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String gridCell;
        private String keyword;
        private Long deptId;
        private Integer isKeyTalent;
    }

    public record ReviewSaveRequest(
            @NotBlank String reviewName,
            @NotBlank String period,
            String scopeDesc,
            LocalDate startDate,
            LocalDate endDate,
            String remark
    ) {
    }

    public record ReviewItemUpdateRequest(
            String actionSuggestion,
            Integer isKeyTalent,
            String remark
    ) {
    }

    public record ReviewVO(
            Long id,
            String reviewNo,
            String reviewName,
            String period,
            String scopeDesc,
            LocalDate startDate,
            LocalDate endDate,
            Integer status,
            Integer itemCount,
            String remark,
            LocalDateTime createTime
    ) {
    }

    public record ReviewItemVO(
            Long id,
            Long reviewId,
            Long employeeId,
            String employeeNo,
            String employeeName,
            Long deptId,
            String deptName,
            String positionName,
            BigDecimal performanceScore,
            BigDecimal potentialScore,
            String performanceLevel,
            String potentialLevel,
            String gridCell,
            String gridLabel,
            String actionSuggestion,
            Integer isKeyTalent,
            String remark
    ) {
    }

    public record GridCellVO(
            String cell,
            String label,
            long count,
            String suggestion
    ) {
    }

    public record ReviewDetailVO(
            ReviewVO review,
            java.util.List<GridCellVO> cells,
            long total,
            long keyTalentCount
    ) {
    }

    // ---------------- 导入批次 ----------------

    @Data
    public static class ImportBatchQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String bizType;
        private Integer status;
        private String keyword;
    }

    public record ImportBatchVO(
            Long id,
            String batchNo,
            String bizType,
            String fileName,
            Integer totalRows,
            Integer successRows,
            Integer failedRows,
            Integer status,
            Long operatorId,
            String operatorName,
            String remark,
            LocalDateTime createTime
    ) {
    }

    public record ImportRowVO(
            Long id,
            Long batchId,
            Integer rowNo,
            String employeeNo,
            String employeeName,
            String fieldName,
            String errorMsg,
            String rawData
    ) {
    }
}
