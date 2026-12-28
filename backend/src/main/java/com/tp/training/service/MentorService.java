package com.tp.training.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.entity.MentorEvaluation;
import com.tp.training.entity.MentorPlan;
import com.tp.training.entity.MentorRelation;
import com.tp.training.mapper.MentorEvaluationMapper;
import com.tp.training.mapper.MentorPlanMapper;
import com.tp.training.mapper.MentorRelationMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 导师带教：关系匹配、阶段计划、阶段评价。 */
@Service
public class MentorService {

    private final MentorRelationMapper relationMapper;
    private final MentorPlanMapper planMapper;
    private final MentorEvaluationMapper evaluationMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final EmployeeSkillMapper skillMapper;
    private final PerformanceRecordMapper performanceMapper;

    public MentorService(MentorRelationMapper relationMapper,
                         MentorPlanMapper planMapper,
                         MentorEvaluationMapper evaluationMapper,
                         EmployeeMapper employeeMapper,
                         DepartmentMapper departmentMapper,
                         PositionMapper positionMapper,
                         EmployeeSkillMapper skillMapper,
                         PerformanceRecordMapper performanceMapper) {
        this.relationMapper = relationMapper;
        this.planMapper = planMapper;
        this.evaluationMapper = evaluationMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
        this.skillMapper = skillMapper;
        this.performanceMapper = performanceMapper;
    }

    public PageResult<TrainingS2Dtos.MentorRelationVO> relations(TrainingS2Dtos.MentorQuery q,
                                                                 CurrentUser user) {
        var wrapper = Wrappers.<MentorRelation>lambdaQuery()
                .eq(q.getStatus() != null, MentorRelation::getStatus, q.getStatus())
                .eq(q.getDeptId() != null, MentorRelation::getDeptId, q.getDeptId())
                .and(StringUtils.hasText(q.getKeyword()), w -> w
                        .like(MentorRelation::getMentorName, q.getKeyword())
                        .or().like(MentorRelation::getMenteeName, q.getKeyword()))
                .orderByAsc(MentorRelation::getStatus)
                .orderByDesc(MentorRelation::getMatchScore)
                .orderByDesc(MentorRelation::getId);
        ScopeHelper.apply(wrapper, MentorRelation::getDeptId, MentorRelation::getMenteeId, user);
        Page<MentorRelation> page = relationMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        if (page.getRecords().isEmpty()) {
            return PageResult.of(page, List.of());
        }
        List<Long> relationIds = page.getRecords().stream().map(MentorRelation::getId).toList();
        Map<Long, Long> planCounts = planMapper.selectList(Wrappers.<MentorPlan>lambdaQuery()
                        .in(MentorPlan::getRelationId, relationIds))
                .stream().collect(Collectors.groupingBy(MentorPlan::getRelationId, Collectors.counting()));
        Map<Long, List<MentorEvaluation>> evaluations = evaluationMapper.selectList(
                        Wrappers.<MentorEvaluation>lambdaQuery().in(MentorEvaluation::getRelationId, relationIds))
                .stream().collect(Collectors.groupingBy(MentorEvaluation::getRelationId));
        Map<Long, String> deptNames = departmentNames();

        return PageResult.of(page, page.getRecords().stream().map(r -> {
            List<MentorEvaluation> evals = evaluations.getOrDefault(r.getId(), List.of());
            BigDecimal avgMentor = evals.stream().map(MentorEvaluation::getMentorScore)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (!evals.isEmpty()) {
                avgMentor = avgMentor.divide(BigDecimal.valueOf(evals.size()), 2, RoundingMode.HALF_UP);
            }
            return new TrainingS2Dtos.MentorRelationVO(
                    r.getId(), r.getMentorId(), r.getMentorName(), r.getMenteeId(), r.getMenteeName(),
                    r.getDeptId(), deptNames.getOrDefault(r.getDeptId(), ""), r.getSkillIds(),
                    r.getMatchScore(), r.getRelationType(), r.getStartDate(), r.getEndDate(),
                    r.getStatus(), planCounts.getOrDefault(r.getId(), 0L), avgMentor);
        }).toList());
    }

    @Transactional
    public Long createRelation(TrainingS2Dtos.RelationSaveRequest req, CurrentUser user) {
        if (req.mentorId().equals(req.menteeId())) {
            throw new BizException(400, "导师与学员不能是同一人");
        }
        Employee mentor = requireActive(req.mentorId());
        Employee mentee = visibleEmployee(req.menteeId(), user);
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(mentor.getDeptId(), user.deptId())) {
            throw new BizException(403, "只能选择本部门导师");
        }
        MentorRelation exists = relationMapper.selectOne(Wrappers.<MentorRelation>lambdaQuery()
                .eq(MentorRelation::getMentorId, req.mentorId())
                .eq(MentorRelation::getMenteeId, req.menteeId())
                .eq(MentorRelation::getStatus, 1)
                .last("LIMIT 1"));
        if (exists != null) {
            throw new BizException(2003, "该导师与学员已有进行中的带教关系");
        }
        BigDecimal match = matchScore(mentor, mentee);
        MentorRelation relation = new MentorRelation();
        relation.setMentorId(mentor.getId());
        relation.setMentorName(mentor.getName());
        relation.setMenteeId(mentee.getId());
        relation.setMenteeName(mentee.getName());
        relation.setDeptId(mentee.getDeptId());
        relation.setSkillIds(req.skillIds());
        relation.setMatchScore(match);
        relation.setRelationType(StringUtils.hasText(req.relationType()) ? req.relationType() : "OFFICIAL");
        relation.setStartDate(req.startDate() == null ? LocalDate.now() : req.startDate());
        relation.setStatus(1);
        relationMapper.insert(relation);
        return relation.getId();
    }

    @Transactional
    public void closeRelation(Long id, CurrentUser user) {
        MentorRelation relation = requireRelation(id, user);
        if (relation.getStatus() != null && relation.getStatus() == 2) {
            throw new BizException(400, "带教关系已结束");
        }
        relation.setStatus(2);
        relation.setEndDate(LocalDate.now());
        relationMapper.updateById(relation);
    }

    public List<TrainingS2Dtos.MentorPlanVO> plans(Long relationId, CurrentUser user) {
        requireRelation(relationId, user);
        return planMapper.selectList(Wrappers.<MentorPlan>lambdaQuery()
                        .eq(MentorPlan::getRelationId, relationId)
                        .orderByAsc(MentorPlan::getStageNo))
                .stream().map(p -> new TrainingS2Dtos.MentorPlanVO(
                        p.getId(), p.getRelationId(), p.getStageNo(), p.getStageName(), p.getObjective(),
                        p.getAction(), p.getStartDate(), p.getEndDate(), p.getStatus(), p.getProgress(),
                        p.getRemark())).toList();
    }

    @Transactional
    public Long savePlan(Long relationId, TrainingS2Dtos.MentorPlanSaveRequest req, CurrentUser user) {
        requireRelation(relationId, user);
        MentorPlan owner = planMapper.selectOne(Wrappers.<MentorPlan>lambdaQuery()
                .eq(MentorPlan::getRelationId, relationId)
                .eq(MentorPlan::getStageNo, req.stageNo())
                .last("LIMIT 1"));
        MentorPlan plan = owner == null ? new MentorPlan() : owner;
        plan.setRelationId(relationId);
        plan.setStageNo(req.stageNo());
        plan.setStageName(req.stageName().trim());
        plan.setObjective(req.objective());
        plan.setAction(req.action());
        plan.setStartDate(req.startDate());
        plan.setEndDate(req.endDate());
        plan.setStatus(req.status() == null ? 0 : req.status());
        plan.setProgress(req.progress() == null ? BigDecimal.ZERO : req.progress());
        plan.setRemark(req.remark());
        if (owner == null) {
            planMapper.insert(plan);
        } else {
            planMapper.updateById(plan);
        }
        return plan.getId();
    }

    public List<TrainingS2Dtos.MentorEvaluationVO> evaluations(Long relationId, CurrentUser user) {
        requireRelation(relationId, user);
        return evaluationMapper.selectList(Wrappers.<MentorEvaluation>lambdaQuery()
                        .eq(MentorEvaluation::getRelationId, relationId)
                        .orderByAsc(MentorEvaluation::getStageNo))
                .stream().map(e -> new TrainingS2Dtos.MentorEvaluationVO(
                        e.getId(), e.getRelationId(), e.getStageNo(), e.getMentorScore(),
                        e.getMenteeScore(), e.getComment(), e.getEvaluatedAt())).toList();
    }

    @Transactional
    public Long saveEvaluation(Long relationId,
                               TrainingS2Dtos.MentorEvaluationSaveRequest req,
                               CurrentUser user) {
        requireRelation(relationId, user);
        MentorEvaluation owner = evaluationMapper.selectOne(Wrappers.<MentorEvaluation>lambdaQuery()
                .eq(MentorEvaluation::getRelationId, relationId)
                .eq(MentorEvaluation::getStageNo, req.stageNo())
                .last("LIMIT 1"));
        MentorEvaluation evaluation = owner == null ? new MentorEvaluation() : owner;
        evaluation.setRelationId(relationId);
        evaluation.setStageNo(req.stageNo());
        evaluation.setMentorScore(clamp(req.mentorScore()));
        evaluation.setMenteeScore(clamp(req.menteeScore()));
        evaluation.setComment(req.comment());
        evaluation.setEvaluatedAt(req.evaluatedAt() == null ? LocalDate.now() : req.evaluatedAt());
        if (owner == null) {
            evaluationMapper.insert(evaluation);
        } else {
            evaluationMapper.updateById(evaluation);
        }
        return evaluation.getId();
    }

    // ---------- 内部 ----------

    /** 匹配分 = 同部门30 + 技能互补25 + 导师绩效20 + 带教年限15 + 意愿10。 */
    private BigDecimal matchScore(Employee mentor, Employee mentee) {
        double score = Objects.equals(mentor.getDeptId(), mentee.getDeptId()) ? 30 : 0;
        Set<Long> mentorSkills = skillsOf(mentor.getId());
        Set<Long> menteeSkills = skillsOf(mentee.getId());
        if (!menteeSkills.isEmpty()) {
            long overlap = menteeSkills.stream().filter(mentorSkills::contains).count();
            score += 25.0 * overlap / menteeSkills.size();
        } else {
            score += 10;
        }
        score += performanceOf(mentor.getId()).compareTo(BigDecimal.valueOf(85)) >= 0 ? 20
                : performanceOf(mentor.getId()).compareTo(BigDecimal.valueOf(75)) >= 0 ? 15 : 10;
        double years = mentor.getWorkYears() == null ? 0 : mentor.getWorkYears().doubleValue();
        score += years >= 8 ? 15 : years >= 5 ? 10 : 5;
        score += 10;
        return BigDecimal.valueOf(Math.min(100, score)).setScale(2, RoundingMode.HALF_UP);
    }

    private Set<Long> skillsOf(Long employeeId) {
        return skillMapper.selectList(Wrappers.<EmployeeSkill>lambdaQuery()
                        .eq(EmployeeSkill::getEmployeeId, employeeId))
                .stream().map(EmployeeSkill::getSkillId).collect(Collectors.toSet());
    }

    private BigDecimal performanceOf(Long employeeId) {
        PerformanceRecord record = performanceMapper.selectOne(Wrappers.<PerformanceRecord>lambdaQuery()
                .eq(PerformanceRecord::getEmployeeId, employeeId)
                .orderByDesc(PerformanceRecord::getPerfYear)
                .orderByDesc(PerformanceRecord::getId)
                .last("LIMIT 1"));
        return record == null || record.getScore() == null ? BigDecimal.valueOf(60) : record.getScore();
    }

    private MentorRelation requireRelation(Long id, CurrentUser user) {
        MentorRelation relation = relationMapper.selectById(id);
        if (relation == null) {
            throw new BizException(404, "带教关系不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !Objects.equals(user.deptId(), relation.getDeptId())) {
                throw new BizException(403, "无权维护其他部门带教关系");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(relation.getMenteeId()))) {
                throw new BizException(403, "无权维护他人带教关系");
            }
        }
        return relation;
    }

    private Employee requireActive(Long id) {
        Employee employee = employeeMapper.selectById(id);
        if (employee == null || (employee.getStatus() != null && employee.getStatus() == 3)) {
            throw new BizException(404, "导师不存在或已离职");
        }
        return employee;
    }

    private Employee visibleEmployee(Long id, CurrentUser user) {
        Employee employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw new BizException(404, "员工不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(user.deptId(), employee.getDeptId())) {
            throw new BizException(403, "无权操作其他部门员工");
        }
        return employee;
    }

    private BigDecimal clamp(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO
                : value.compareTo(BigDecimal.valueOf(100)) > 0 ? BigDecimal.valueOf(100) : value;
    }

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }
}
