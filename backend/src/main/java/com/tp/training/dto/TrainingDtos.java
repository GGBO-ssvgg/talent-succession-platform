package com.tp.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class TrainingDtos {

    private TrainingDtos() {
    }

    public record CategoryVO(Long id, String name, Integer sortNo, long courseCount) {
    }

    public record CategorySaveRequest(@NotBlank(message = "分类名称不能为空") String categoryName, Integer sortNo) {
    }

    public record CourseVO(
            Long id,
            Long categoryId,
            String categoryName,
            String courseName,
            String courseType,
            String skillNames,
            Long applicablePositionId,
            String applicablePositionName,
            Integer difficulty,
            BigDecimal durationHours,
            String provider,
            String outline,
            Integer status
    ) {
    }

    public record CourseSaveRequest(
            @NotNull(message = "分类不能为空") Long categoryId,
            @NotBlank(message = "课程名称不能为空") String courseName,
            String courseType,
            Long skillId,
            Long applicablePositionId,
            Integer difficulty,
            BigDecimal durationHours,
            String provider,
            String outline,
            Integer status
    ) {
    }

    public record NodeVO(
            Long id,
            Integer stageNo,
            String stageName,
            Long courseId,
            String courseName,
            Integer seqNo,
            Integer difficulty,
            BigDecimal durationHours,
            String preNodeIds,
            Integer requiredFlag,
            String targetSkills
    ) {
    }

    public record NodeItem(
            Integer stageNo,
            String stageName,
            @NotNull(message = "课程不能为空") Long courseId,
            Integer seqNo,
            String preNodeIds,
            Integer requiredFlag,
            String targetSkills
    ) {
    }

    public record TemplateVO(
            Long id,
            String templateName,
            Long targetPositionId,
            String positionName,
            String applicableLevel,
            BigDecimal totalHours,
            String description,
            Integer status,
            List<NodeVO> nodes
    ) {
    }

    public record TemplateSaveRequest(
            @NotBlank(message = "模板名称不能为空") String templateName,
            Long targetPositionId,
            String applicableLevel,
            String description,
            List<NodeItem> nodes
    ) {
    }

    public record GenerateRequest(
            @NotNull(message = "员工不能为空") Long employeeId,
            @NotNull(message = "目标岗位不能为空") Long targetPositionId,
            Long templateId,
            LocalDate startDate
    ) {
    }

    public record TaskVO(
            Long id,
            Integer stageNo,
            Integer seqNo,
            Long courseId,
            String courseName,
            Integer difficulty,
            BigDecimal durationHours,
            Integer taskStatus,
            BigDecimal score
    ) {
    }

    public record InstanceVO(
            Long id,
            Long employeeId,
            String employeeName,
            String deptName,
            Long targetPositionId,
            String targetPositionName,
            String gapSkills,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal progress,
            Integer status,
            String generatedBy,
            List<TaskVO> tasks
    ) {
    }

    public record GenerateResult(
            Long instanceId,
            int taskCount,
            BigDecimal totalHours,
            String gapSkills,
            String message
    ) {
    }

    public record SimulateRequest(
            @NotNull(message = "参与率不能为空") BigDecimal joinRate,
            @NotNull(message = "通过率不能为空") BigDecimal passRate
    ) {
    }

    public record EffectVO(
            Long id,
            Long instanceId,
            BigDecimal joinRate,
            BigDecimal passRate,
            BigDecimal scoreBefore,
            BigDecimal scoreAfter,
            BigDecimal improveValue,
            Integer simulateFlag,
            LocalDateTime createTime
    ) {
    }
}
