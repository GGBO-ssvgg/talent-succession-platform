package com.tp.archive.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public final class SkillDtos {

    private SkillDtos() {
    }

    public record SkillItem(Long id, String name, String desc, Integer isCore) {
    }

    public record CategoryNode(Long id, String name, Integer sortNo, List<SkillItem> skills) {
    }

    public record CategorySaveRequest(
            @NotBlank(message = "分类名称不能为空") String categoryName,
            Integer sortNo
    ) {
    }

    public record SkillSaveRequest(
            @NotNull(message = "分类不能为空") Long categoryId,
            @NotBlank(message = "技能名称不能为空") String skillName,
            String skillDesc,
            Integer isCore
    ) {
    }

    public record EmployeeSkillVO(
            Long skillId,
            String skillName,
            String categoryName,
            Integer skillLevel,
            Integer masteryMonths,
            Integer certFlag,
            LocalDate lastUseDate
    ) {
    }

    public record EmployeeSkillSaveRequest(
            @NotNull(message = "技能不能为空") Long skillId,
            @NotNull(message = "技能等级不能为空")
            @Min(value = 1, message = "技能等级 1~5")
            @Max(value = 5, message = "技能等级 1~5") Integer skillLevel,
            Integer masteryMonths,
            Integer certFlag
    ) {
    }
}
