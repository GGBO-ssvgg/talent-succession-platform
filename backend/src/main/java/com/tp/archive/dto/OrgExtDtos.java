package com.tp.archive.dto;

import java.math.BigDecimal;
import java.util.List;

/** 组织架构与职级相关返回结构（S1）。 */
public final class OrgExtDtos {

    private OrgExtDtos() {
    }

    public record OrgNode(
            Long id,
            Long parentId,
            String deptCode,
            String deptName,
            Long leaderId,
            String leaderName,
            int headcount,
            int onboardCount,
            int gapNum,
            long keyPositionCount,
            BigDecimal rate,
            List<OrgNode> children
    ) {
    }

    public record HeadcountRow(
            Long id,
            Long deptId,
            String deptName,
            Integer year,
            Integer headcount,
            Integer onboardCount,
            Integer gapNum,
            BigDecimal rate,
            String remark
    ) {
    }

    public record HeadcountUpdate(Integer headcount, String remark) {
    }

    public record GradeRow(
            Long id,
            String gradeCode,
            String gradeName,
            String series,
            Integer levelNo,
            Long jobFamilyId,
            String familyName,
            BigDecimal minSalary,
            BigDecimal maxSalary
    ) {
    }
}
