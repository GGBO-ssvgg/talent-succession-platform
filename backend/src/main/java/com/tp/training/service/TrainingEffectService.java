package com.tp.training.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.common.BizException;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.entity.TrainingEvaluation;
import com.tp.training.entity.TrainingProgram;
import com.tp.training.mapper.TrainingEvaluationMapper;
import com.tp.training.mapper.TrainingProgramMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 培训效果：柯氏四级评估与项目 ROI 汇总。 */
@Service
public class TrainingEffectService {

    private final TrainingEvaluationMapper evaluationMapper;
    private final TrainingProgramMapper programMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;

    public TrainingEffectService(TrainingEvaluationMapper evaluationMapper,
                                 TrainingProgramMapper programMapper,
                                 EmployeeMapper employeeMapper,
                                 DepartmentMapper departmentMapper) {
        this.evaluationMapper = evaluationMapper;
        this.programMapper = programMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
    }

    public List<TrainingS2Dtos.EvaluationVO> evaluations(Long programId,
                                                        TrainingS2Dtos.EvaluationQuery q,
                                                        CurrentUser user) {
        TrainingProgram program = requireProgram(programId, user);
        var wrapper = Wrappers.<TrainingEvaluation>lambdaQuery()
                .eq(TrainingEvaluation::getProgramId, programId)
                .like(StringUtils.hasText(q.getKeyword()), TrainingEvaluation::getEmployeeName, q.getKeyword())
                .orderByDesc(TrainingEvaluation::getEvaluatedAt)
                .orderByAsc(TrainingEvaluation::getId);
        ScopeHelper.apply(wrapper, TrainingEvaluation::getDeptId, TrainingEvaluation::getEmployeeId, user);
        Map<Long, String> deptNames = departmentNames();
        return evaluationMapper.selectList(wrapper).stream()
                .map(e -> new TrainingS2Dtos.EvaluationVO(
                        e.getId(), e.getProgramId(), program.getProgramName(), e.getEmployeeId(),
                        e.getEmployeeName(), e.getDeptId(), deptNames.getOrDefault(e.getDeptId(), ""),
                        e.getL1Score(), e.getL2Score(), e.getL3Score(), e.getL4Value(), e.getRoi(),
                        e.getEvaluatedAt(), e.getComment()))
                .toList();
    }

    public TrainingS2Dtos.EffectSummaryVO summary(Long programId, CurrentUser user) {
        TrainingProgram program = requireProgram(programId, user);
        var wrapper = Wrappers.<TrainingEvaluation>lambdaQuery()
                .eq(TrainingEvaluation::getProgramId, programId);
        ScopeHelper.apply(wrapper, TrainingEvaluation::getDeptId, TrainingEvaluation::getEmployeeId, user);
        List<TrainingEvaluation> rows = evaluationMapper.selectList(wrapper);
        long count = rows.size();
        BigDecimal avgL1 = average(rows, TrainingEvaluation::getL1Score);
        BigDecimal avgL2 = average(rows, TrainingEvaluation::getL2Score);
        BigDecimal avgL3 = average(rows, TrainingEvaluation::getL3Score);
        BigDecimal avgL4 = average(rows, TrainingEvaluation::getL4Value);
        BigDecimal avgRoi = average(rows, TrainingEvaluation::getRoi);
        BigDecimal costPerPerson = costPerPerson(program);
        return new TrainingS2Dtos.EffectSummaryVO(
                programId, program.getProgramName(), count, avgL1, avgL2, avgL3, avgL4, avgRoi,
                program.getActualCost() == null ? BigDecimal.ZERO : program.getActualCost(),
                costPerPerson);
    }

    @Transactional
    public Long saveEvaluation(TrainingS2Dtos.EvaluationSaveRequest req, CurrentUser user) {
        TrainingProgram program = requireProgram(req.programId(), user);
        Employee employee = visibleEmployee(req.employeeId(), user);
        TrainingEvaluation evaluation = evaluationMapper.selectOne(Wrappers.<TrainingEvaluation>lambdaQuery()
                .eq(TrainingEvaluation::getProgramId, req.programId())
                .eq(TrainingEvaluation::getEmployeeId, req.employeeId())
                .last("LIMIT 1"));
        if (evaluation == null) {
            evaluation = new TrainingEvaluation();
            evaluation.setProgramId(req.programId());
            evaluation.setEmployeeId(employee.getId());
        }
        evaluation.setDeptId(employee.getDeptId());
        evaluation.setEmployeeName(employee.getName());
        evaluation.setL1Score(clamp(req.l1Score()));
        evaluation.setL2Score(clamp(req.l2Score()));
        evaluation.setL3Score(clamp(req.l3Score()));
        BigDecimal l4 = req.l4Value() == null ? BigDecimal.ZERO : req.l4Value();
        evaluation.setL4Value(l4);
        evaluation.setRoi(req.roi() == null ? computeRoi(l4, costPerPerson(program)) : req.roi());
        evaluation.setEvaluatedAt(req.evaluatedAt() == null ? LocalDate.now() : req.evaluatedAt());
        evaluation.setComment(req.comment());
        if (evaluation.getId() == null) {
            evaluationMapper.insert(evaluation);
        } else {
            evaluationMapper.updateById(evaluation);
        }
        return evaluation.getId();
    }

    // ---------- 内部 ----------

    private BigDecimal computeRoi(BigDecimal l4Value, BigDecimal costPerPerson) {
        if (costPerPerson.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return l4Value.divide(costPerPerson, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal costPerPerson(TrainingProgram program) {
        if (program.getActualCost() != null && program.getActualCost().compareTo(BigDecimal.ZERO) > 0
                && program.getEnrolledNum() != null && program.getEnrolledNum() > 0) {
            return program.getActualCost().divide(BigDecimal.valueOf(program.getEnrolledNum()),
                    2, RoundingMode.HALF_UP);
        }
        if (program.getBudget() != null && program.getBudget().compareTo(BigDecimal.ZERO) > 0
                && program.getTargetNum() != null && program.getTargetNum() > 0) {
            return program.getBudget().divide(BigDecimal.valueOf(program.getTargetNum()),
                    2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal average(List<TrainingEvaluation> rows,
                               java.util.function.Function<TrainingEvaluation, BigDecimal> getter) {
        List<BigDecimal> values = rows.stream().map(getter).filter(Objects::nonNull).toList();
        if (values.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal clamp(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return value.compareTo(BigDecimal.valueOf(100)) > 0
                ? BigDecimal.valueOf(100) : value.setScale(2, RoundingMode.HALF_UP);
    }

    private TrainingProgram requireProgram(Long id, CurrentUser user) {
        TrainingProgram program = programMapper.selectById(id);
        if (program == null) {
            throw new BizException(404, "培训项目不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && user.dataScope() == 2 && !Objects.equals(user.deptId(), program.getDeptId())) {
            throw new BizException(403, "无权访问其他部门培训项目");
        }
        return program;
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

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }
}
