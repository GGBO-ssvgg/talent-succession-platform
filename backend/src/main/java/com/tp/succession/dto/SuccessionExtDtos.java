package com.tp.succession.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** S1 梯队扩展：胜任力模型、继任计划、留人干预的返回与请求结构。 */
public final class SuccessionExtDtos {

    private SuccessionExtDtos() {
    }

    public record ModelVO(Long id, String modelCode, String modelName, Long jobFamilyId, String familyName,
                          String series, String version, Integer status, String description,
                          int itemCount, LocalDateTime updateTime) {
    }

    public record ItemInput(Long id, String itemType, Long skillId, String itemName,
                            Integer requiredLevel, BigDecimal weight, String itemDesc, Integer sortNo) {
    }

    public record ModelSaveRequest(String modelCode, String modelName, Long jobFamilyId, String series,
                                   String version, String description, List<ItemInput> items) {
    }

    public record ItemVO(Long id, Long modelId, String itemType, Long skillId, String itemName,
                         Integer requiredLevel, BigDecimal weight, String itemDesc, Integer sortNo) {
    }

    public record PlanVO(Long id, String planNo, String planName, Integer year, Long deptId, String deptName,
                         Long keyPositionId, String positionName, Integer targetNum, Integer readyNum,
                         BigDecimal achievementRate, Integer status, Long ownerId, String remark,
                         int candidateCount, LocalDateTime updateTime) {
    }

    public record PlanSaveRequest(String planName, Integer year, Long deptId, Long keyPositionId,
                                  Integer targetNum, Long ownerId, String remark) {
    }

    public record PlanCandidateVO(Long id, Long planId, Long employeeId, String employeeName, String employeeNo,
                                  Long deptId, String deptName, String positionName, String readiness,
                                  BigDecimal readinessScore, String actionPlan, LocalDate targetDate,
                                  Integer status, String remark) {
    }

    public record CandidateUpdateRequest(String readiness, BigDecimal readinessScore, String actionPlan,
                                         LocalDate targetDate, Integer status, String remark) {
    }

    public record ReadinessVO(Long planId, String planName, Integer targetNum, Integer readyNum,
                              BigDecimal achievementRate, int candidateTotal, int immediateTotal,
                              int oneYearTotal, int twoYearTotal, LocalDate snapshotDate,
                              List<SnapshotPoint> trend) {
    }

    public record SnapshotPoint(LocalDate snapshotDate, Integer candidateTotal, Integer readyTotal,
                                BigDecimal achievementRate) {
    }

    public record MeasureVO(Long id, String measureCode, String measureName, String measureType,
                            BigDecimal costEstimate, Integer durationDays, String description, Integer status) {
    }

    public record MeasureSaveRequest(String measureCode, String measureName, String measureType,
                                     BigDecimal costEstimate, Integer durationDays, String description,
                                     Integer status) {
    }

    public record InterventionVO(Long id, String interventionNo, Long warningId, Long employeeId,
                                 String employeeName, String employeeNo, Long deptId, String deptName,
                                 Long measureId, String measureName, BigDecimal riskScoreBefore,
                                 BigDecimal riskScoreAfter, BigDecimal effectRate, Long ownerId,
                                 LocalDate startDate, LocalDate planEndDate, Integer status,
                                 LocalDateTime closeTime, String remark, int followCount,
                                 LocalDateTime createTime) {
    }

    public record InterventionCreateRequest(Long warningId, Long employeeId, Long measureId, Long ownerId,
                                            LocalDate startDate, LocalDate planEndDate, String remark) {
    }

    public record FollowUpRequest(Integer followDay, LocalDate followDate, BigDecimal riskScore,
                                  String effectDesc, String remark) {
    }

    public record FollowUpVO(Long id, Long interventionId, Integer followDay, LocalDate followDate,
                             BigDecimal riskScore, String effectDesc, Long operatorId, String remark) {
    }

    public record EffectSummary(long total, long ongoing, long completed, long terminated,
                                BigDecimal avgEffectRate, long improved, long unchanged, long worsened) {
    }
}
