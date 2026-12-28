package com.tp.archive.dto;

import com.tp.archive.entity.EmployeeContract;
import com.tp.archive.entity.EmployeeEducation;
import com.tp.archive.entity.EmployeeJobHistory;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.PotentialAssessment;

import java.util.List;

/** 员工 360：档案 + 教育 + 合同 + 任职历史 + 技能 + 最近绩效/潜力。 */
public record Employee360VO(
        EmployeeVO employee,
        List<EmployeeEducation> educations,
        List<EmployeeContract> contracts,
        List<EmployeeJobHistory> jobHistory,
        List<EmployeeSkill> skills,
        List<String> skillNames,
        PerformanceRecord latestPerformance,
        PotentialAssessment latestPotential,
        int completeness,
        List<String> missingFields
) {
}
