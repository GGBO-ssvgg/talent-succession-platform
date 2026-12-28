package com.tp.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** S2 培育与晋升二期：培训项目、柯氏四级、认证学分、导师带教。 */
public final class TrainingS2Dtos {

    private TrainingS2Dtos() {
    }

    // ---------------- 培训项目 ----------------

    @Data
    public static class ProgramQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String keyword;
        private Integer status;
        private Long deptId;
    }

    @Data
    public static class EnrollmentQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String keyword;
        private Integer status;
        private Long deptId;
    }

    public record ProgramSaveRequest(
            String programNo,
            @NotBlank String programName,
            String programType,
            @NotNull Long deptId,
            Long courseId,
            String trainer,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            String location,
            BigDecimal budget,
            BigDecimal actualCost,
            Integer targetNum,
            Integer status,
            String description
    ) {
    }

    public record ProgramVO(
            Long id,
            String programNo,
            String programName,
            String programType,
            Long deptId,
            String deptName,
            Long courseId,
            String courseName,
            Long ownerId,
            String trainer,
            LocalDate startDate,
            LocalDate endDate,
            String location,
            BigDecimal budget,
            BigDecimal actualCost,
            Integer targetNum,
            Integer enrolledNum,
            Integer status,
            String description,
            long sessionCount,
            long evaluationCount
    ) {
    }

    public record SessionSaveRequest(
            @NotBlank String sessionNo,
            @NotBlank String sessionName,
            Long courseId,
            String trainer,
            @NotNull LocalDateTime startTime,
            @NotNull LocalDateTime endTime,
            String location,
            BigDecimal hours,
            Integer status
    ) {
    }

    public record SessionVO(
            Long id,
            Long programId,
            String sessionNo,
            String sessionName,
            Long courseId,
            String courseName,
            String trainer,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String location,
            BigDecimal hours,
            Integer status
    ) {
    }

    public record EnrollmentVO(
            Long id,
            Long programId,
            Long employeeId,
            String employeeNo,
            String employeeName,
            Long deptId,
            String deptName,
            String positionName,
            String source,
            LocalDateTime enrollTime,
            Integer status,
            BigDecimal score,
            LocalDateTime completedAt,
            String remark
    ) {
    }

    public record EnrollRequest(@NotNull Long employeeId, String source, String remark) {
    }

    public record AttendanceVO(
            Long id,
            Long sessionId,
            Long employeeId,
            String employeeName,
            Integer status,
            LocalDateTime checkinTime,
            String remark
    ) {
    }

    public record AttendanceItem(@NotNull Long employeeId, @NotNull Integer status, String remark) {
    }

    public record AttendanceRequest(List<AttendanceItem> items) {
    }

    // ---------------- 柯氏四级 ----------------

    @Data
    public static class EvaluationQuery {
        private Long programId;
        private String keyword;
    }

    public record EvaluationSaveRequest(
            @NotNull Long programId,
            @NotNull Long employeeId,
            BigDecimal l1Score,
            BigDecimal l2Score,
            BigDecimal l3Score,
            BigDecimal l4Value,
            BigDecimal roi,
            LocalDate evaluatedAt,
            String comment
    ) {
    }

    public record EvaluationVO(
            Long id,
            Long programId,
            String programName,
            Long employeeId,
            String employeeName,
            Long deptId,
            String deptName,
            BigDecimal l1Score,
            BigDecimal l2Score,
            BigDecimal l3Score,
            BigDecimal l4Value,
            BigDecimal roi,
            LocalDate evaluatedAt,
            String comment
    ) {
    }

    public record EffectSummaryVO(
            Long programId,
            String programName,
            long evaluatedCount,
            BigDecimal avgL1,
            BigDecimal avgL2,
            BigDecimal avgL3,
            BigDecimal avgL4,
            BigDecimal avgRoi,
            BigDecimal totalCost,
            BigDecimal costPerPerson
    ) {
    }

    // ---------------- 认证与学分 ----------------

    @Data
    public static class EmployeeCertQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String keyword;
        private String certType;
        private Integer status;
        private Long deptId;
    }

    public record CertificationVO(
            Long id,
            String certCode,
            String certName,
            String certType,
            String issuer,
            String level,
            BigDecimal credit,
            Integer validMonths,
            String description,
            Integer status,
            long holderCount
    ) {
    }

    public record EmployeeCertVO(
            Long id,
            Long employeeId,
            String employeeNo,
            String employeeName,
            Long deptId,
            String deptName,
            Long certificationId,
            String certName,
            String certType,
            String certNo,
            LocalDate issueDate,
            LocalDate expireDate,
            Integer status,
            BigDecimal creditEarned,
            String remark
    ) {
    }

    public record GrantCertRequest(
            @NotNull Long employeeId,
            @NotNull Long certificationId,
            String certNo,
            LocalDate issueDate,
            LocalDate expireDate,
            String remark
    ) {
    }

    @Data
    public static class CreditQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private Long employeeId;
        private Integer year;
        private String sourceType;
        private Long deptId;
    }

    public record CreditRecordVO(
            Long id,
            Long employeeId,
            String employeeName,
            Long deptId,
            String deptName,
            String sourceType,
            Long sourceId,
            BigDecimal credit,
            Integer year,
            String reason,
            LocalDate recordDate
    ) {
    }

    public record CreditSummaryVO(
            Long employeeId,
            String employeeNo,
            String employeeName,
            Long deptId,
            String deptName,
            BigDecimal totalCredit,
            BigDecimal courseCredit,
            BigDecimal certCredit,
            BigDecimal mentorCredit,
            long recordCount
    ) {
    }

    // ---------------- 导师带教 ----------------

    @Data
    public static class MentorQuery {
        private long pageNo = 1;
        private long pageSize = 20;
        private String keyword;
        private Integer status;
        private Long deptId;
    }

    public record MentorRelationVO(
            Long id,
            Long mentorId,
            String mentorName,
            Long menteeId,
            String menteeName,
            Long deptId,
            String deptName,
            String skillIds,
            BigDecimal matchScore,
            String relationType,
            LocalDate startDate,
            LocalDate endDate,
            Integer status,
            long planCount,
            BigDecimal avgMentorScore
    ) {
    }

    public record RelationSaveRequest(
            @NotNull Long mentorId,
            @NotNull Long menteeId,
            String skillIds,
            String relationType,
            LocalDate startDate
    ) {
    }

    public record MentorPlanSaveRequest(
            @NotNull Integer stageNo,
            @NotBlank String stageName,
            String objective,
            String action,
            LocalDate startDate,
            LocalDate endDate,
            Integer status,
            BigDecimal progress,
            String remark
    ) {
    }

    public record MentorPlanVO(
            Long id,
            Long relationId,
            Integer stageNo,
            String stageName,
            String objective,
            String action,
            LocalDate startDate,
            LocalDate endDate,
            Integer status,
            BigDecimal progress,
            String remark
    ) {
    }

    public record MentorEvaluationSaveRequest(
            @NotNull Integer stageNo,
            BigDecimal mentorScore,
            BigDecimal menteeScore,
            String comment,
            LocalDate evaluatedAt
    ) {
    }

    public record MentorEvaluationVO(
            Long id,
            Long relationId,
            Integer stageNo,
            BigDecimal mentorScore,
            BigDecimal menteeScore,
            String comment,
            LocalDate evaluatedAt
    ) {
    }
}
