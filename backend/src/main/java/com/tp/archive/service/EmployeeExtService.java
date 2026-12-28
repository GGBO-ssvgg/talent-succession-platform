package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.dto.Employee360VO;
import com.tp.archive.dto.EmployeeVO;
import com.tp.archive.entity.EmployeeContract;
import com.tp.archive.entity.EmployeeEducation;
import com.tp.archive.entity.EmployeeJobHistory;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.entity.Skill;
import com.tp.archive.mapper.EmployeeContractMapper;
import com.tp.archive.mapper.EmployeeEducationMapper;
import com.tp.archive.mapper.EmployeeJobHistoryMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.archive.mapper.SkillMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 员工 360 聚合查询。 */
@Service
public class EmployeeExtService {

    private final EmployeeService employeeService;
    private final EmployeeEducationMapper educationMapper;
    private final EmployeeContractMapper contractMapper;
    private final EmployeeJobHistoryMapper jobHistoryMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final SkillMapper skillMapper;
    private final PerformanceRecordMapper performanceMapper;
    private final PotentialAssessmentMapper potentialMapper;

    public EmployeeExtService(EmployeeService employeeService,
                              EmployeeEducationMapper educationMapper,
                              EmployeeContractMapper contractMapper,
                              EmployeeJobHistoryMapper jobHistoryMapper,
                              EmployeeSkillMapper employeeSkillMapper,
                              SkillMapper skillMapper,
                              PerformanceRecordMapper performanceMapper,
                              PotentialAssessmentMapper potentialMapper) {
        this.employeeService = employeeService;
        this.educationMapper = educationMapper;
        this.contractMapper = contractMapper;
        this.jobHistoryMapper = jobHistoryMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.skillMapper = skillMapper;
        this.performanceMapper = performanceMapper;
        this.potentialMapper = potentialMapper;
    }

    public Employee360VO get360(Long id, CurrentUser user) {
        EmployeeVO employee = employeeService.get(id, user);
        List<EmployeeEducation> educations = educationMapper.selectList(Wrappers.<EmployeeEducation>lambdaQuery()
                .eq(EmployeeEducation::getEmployeeId, id).orderByDesc(EmployeeEducation::getEndDate));
        List<EmployeeContract> contracts = contractMapper.selectList(Wrappers.<EmployeeContract>lambdaQuery()
                .eq(EmployeeContract::getEmployeeId, id).orderByDesc(EmployeeContract::getStartDate));
        List<EmployeeJobHistory> history = jobHistoryMapper.selectList(Wrappers.<EmployeeJobHistory>lambdaQuery()
                .eq(EmployeeJobHistory::getEmployeeId, id).orderByDesc(EmployeeJobHistory::getStartDate));
        List<EmployeeSkill> skills = employeeSkillMapper.selectList(Wrappers.<EmployeeSkill>lambdaQuery()
                .eq(EmployeeSkill::getEmployeeId, id).orderByDesc(EmployeeSkill::getSkillLevel));
        Map<Long, String> skillNames = skillMapper.selectList(null).stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getSkillName, (a, b) -> a));
        List<String> names = skills.stream()
                .map(s -> skillNames.get(s.getSkillId())).filter(Objects::nonNull).toList();

        PerformanceRecord performance = performanceMapper.selectOne(Wrappers.<PerformanceRecord>lambdaQuery()
                .eq(PerformanceRecord::getEmployeeId, id)
                .orderByDesc(PerformanceRecord::getPerfYear)
                .orderByDesc(PerformanceRecord::getPerfPeriod)
                .last("LIMIT 1"));
        PotentialAssessment potential = potentialMapper.selectOne(Wrappers.<PotentialAssessment>lambdaQuery()
                .eq(PotentialAssessment::getEmployeeId, id)
                .orderByDesc(PotentialAssessment::getAssessYear)
                .last("LIMIT 1"));

        List<String> missing = new ArrayList<>();
        if (!StringUtils.hasText(employee.employeeNo())) missing.add("工号");
        if (!StringUtils.hasText(employee.name())) missing.add("姓名");
        if (employee.deptId() == null) missing.add("部门");
        if (employee.positionId() == null) missing.add("岗位");
        if (employee.hireDate() == null) missing.add("入职日期");
        if (!StringUtils.hasText(employee.education())) missing.add("学历");
        if (employee.birthDate() == null) missing.add("出生日期");
        if (!StringUtils.hasText(employee.phone())) missing.add("手机号");
        if (!StringUtils.hasText(employee.email())) missing.add("邮箱");
        if (contracts.isEmpty()) missing.add("合同");
        if (performance == null) missing.add("绩效");
        int completeness = (int) Math.round((11 - missing.size()) * 100.0 / 11);

        return new Employee360VO(employee, educations, contracts, history, skills, names,
                performance, potential, completeness, missing);
    }
}
