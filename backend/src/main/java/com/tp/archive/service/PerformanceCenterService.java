package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.PerformanceCalibration;
import com.tp.archive.entity.PerformanceCycle;
import com.tp.archive.entity.PerformanceGoal;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PerformanceCalibrationMapper;
import com.tp.archive.mapper.PerformanceCycleMapper;
import com.tp.archive.mapper.PerformanceGoalMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 绩效周期 / 目标 / 校准（S2）。 */
@Service
public class PerformanceCenterService {

    private final PerformanceCycleMapper cycleMapper;
    private final PerformanceGoalMapper goalMapper;
    private final PerformanceCalibrationMapper calibrationMapper;
    private final PerformanceRecordMapper recordMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;

    public PerformanceCenterService(PerformanceCycleMapper cycleMapper,
                                    PerformanceGoalMapper goalMapper,
                                    PerformanceCalibrationMapper calibrationMapper,
                                    PerformanceRecordMapper recordMapper,
                                    EmployeeMapper employeeMapper,
                                    DepartmentMapper departmentMapper) {
        this.cycleMapper = cycleMapper;
        this.goalMapper = goalMapper;
        this.calibrationMapper = calibrationMapper;
        this.recordMapper = recordMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
    }

    public List<PerformanceCycle> cycles() {
        return cycleMapper.selectList(Wrappers.<PerformanceCycle>lambdaQuery()
                .orderByDesc(PerformanceCycle::getYear)
                .orderByDesc(PerformanceCycle::getId));
    }

    @Transactional
    public Long saveCycle(Long id, ArchiveS2Dtos.CycleSaveRequest req) {
        if (req.startDate().isAfter(req.endDate())) {
            throw new BizException(400, "开始日期不能晚于结束日期");
        }
        PerformanceCycle codeOwner = cycleMapper.selectOne(Wrappers.<PerformanceCycle>lambdaQuery()
                .eq(PerformanceCycle::getCycleCode, req.cycleCode().trim()));
        if (codeOwner != null && !codeOwner.getId().equals(id)) {
            throw new BizException(2003, "绩效周期编码已存在");
        }
        PerformanceCycle entity = id == null ? new PerformanceCycle() : requireCycle(id);
        entity.setCycleCode(req.cycleCode().trim());
        entity.setCycleName(req.cycleName().trim());
        entity.setCycleType(StringUtils.hasText(req.cycleType()) ? req.cycleType() : "YEAR");
        entity.setYear(req.year());
        entity.setStartDate(req.startDate());
        entity.setEndDate(req.endDate());
        entity.setStatus(req.status() == null ? (id == null ? 0 : entity.getStatus()) : req.status());
        entity.setRemark(req.remark());
        if (id == null) {
            entity.setGoalCount(0);
            cycleMapper.insert(entity);
        } else {
            cycleMapper.updateById(entity);
        }
        return entity.getId();
    }

    @Transactional
    public void closeCycle(Long id) {
        PerformanceCycle cycle = requireCycle(id);
        if (cycle.getStatus() != null && cycle.getStatus() == 4) {
            throw new BizException(400, "绩效周期已关闭");
        }
        cycle.setStatus(4);
        cycleMapper.updateById(cycle);
    }

    public PageResult<ArchiveS2Dtos.GoalVO> goals(ArchiveS2Dtos.GoalQuery q, CurrentUser user) {
        var wrapper = Wrappers.<PerformanceGoal>lambdaQuery()
                .eq(q.getCycleId() != null, PerformanceGoal::getCycleId, q.getCycleId())
                .eq(q.getDeptId() != null, PerformanceGoal::getDeptId, q.getDeptId())
                .eq(q.getEmployeeId() != null, PerformanceGoal::getEmployeeId, q.getEmployeeId())
                .eq(q.getStatus() != null, PerformanceGoal::getStatus, q.getStatus())
                .like(q.getKeyword() != null && !q.getKeyword().isBlank(),
                        PerformanceGoal::getGoalName, q.getKeyword())
                .orderByAsc(PerformanceGoal::getCycleId)
                .orderByAsc(PerformanceGoal::getEmployeeId)
                .orderByDesc(PerformanceGoal::getId);
        ScopeHelper.apply(wrapper, PerformanceGoal::getDeptId, PerformanceGoal::getEmployeeId, user);

        Page<PerformanceGoal> page = goalMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        if (page.getRecords().isEmpty()) {
            return PageResult.of(page, List.of());
        }
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        page.getRecords().stream().map(PerformanceGoal::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> cycleNames = cycleMapper.selectList(null).stream()
                .collect(Collectors.toMap(PerformanceCycle::getId, PerformanceCycle::getCycleName, (a, b) -> a));

        return PageResult.of(page, page.getRecords().stream().map(g -> {
            Employee emp = employees.get(g.getEmployeeId());
            return new ArchiveS2Dtos.GoalVO(
                    g.getId(), g.getCycleId(), cycleNames.getOrDefault(g.getCycleId(), ""),
                    g.getEmployeeId(), emp == null ? "" : emp.getEmployeeNo(),
                    emp == null ? "已删除员工" : emp.getName(),
                    g.getDeptId(), deptNames.getOrDefault(g.getDeptId(), ""),
                    g.getGoalName(), g.getGoalType(), g.getWeight(), g.getTargetValue(), g.getUnit(),
                    g.getSelfScore(), g.getLeaderScore(), g.getFinalScore(), g.getStatus(), g.getRemark());
        }).toList());
    }

    @Transactional
    public Long saveGoal(Long id, ArchiveS2Dtos.GoalSaveRequest req, CurrentUser user) {
        PerformanceCycle cycle = requireCycle(req.cycleId());
        if (cycle.getStatus() != null && cycle.getStatus() == 4) {
            throw new BizException(400, "绩效周期已关闭，不能维护目标");
        }
        Employee employee = visibleEmployee(req.employeeId(), user);
        PerformanceGoal nameOwner = goalMapper.selectOne(Wrappers.<PerformanceGoal>lambdaQuery()
                .eq(PerformanceGoal::getCycleId, req.cycleId())
                .eq(PerformanceGoal::getEmployeeId, req.employeeId())
                .eq(PerformanceGoal::getGoalName, req.goalName().trim()));
        if (nameOwner != null && !nameOwner.getId().equals(id)) {
            throw new BizException(2003, "该员工在同一周期下已存在同名目标");
        }
        PerformanceGoal entity = id == null ? new PerformanceGoal() : requireGoal(id, user);
        entity.setCycleId(req.cycleId());
        entity.setEmployeeId(req.employeeId());
        entity.setDeptId(employee.getDeptId());
        entity.setGoalName(req.goalName().trim());
        entity.setGoalType(StringUtils.hasText(req.goalType()) ? req.goalType() : "KPI");
        entity.setWeight(req.weight() == null ? BigDecimal.valueOf(10) : req.weight());
        entity.setTargetValue(req.targetValue());
        entity.setUnit(req.unit());
        entity.setSelfScore(req.selfScore());
        entity.setLeaderScore(req.leaderScore());
        entity.setFinalScore(req.finalScore() != null ? req.finalScore() : req.leaderScore());
        entity.setStatus(req.status() == null ? 0 : req.status());
        entity.setRemark(req.remark());
        if (id == null) {
            goalMapper.insert(entity);
        } else {
            goalMapper.updateById(entity);
        }
        refreshGoalCount(cycle.getId());
        return entity.getId();
    }

    @Transactional
    public void deleteGoal(Long id, CurrentUser user) {
        PerformanceGoal goal = requireGoal(id, user);
        goalMapper.deleteById(id);
        refreshGoalCount(goal.getCycleId());
    }

    public List<ArchiveS2Dtos.CalibrationVO> calibrations(Long cycleId, Long deptId, CurrentUser user) {
        var wrapper = Wrappers.<PerformanceCalibration>lambdaQuery()
                .eq(cycleId != null, PerformanceCalibration::getCycleId, cycleId)
                .eq(deptId != null, PerformanceCalibration::getDeptId, deptId)
                .orderByDesc(PerformanceCalibration::getCalibrateTime)
                .orderByDesc(PerformanceCalibration::getId);
        ScopeHelper.apply(wrapper, PerformanceCalibration::getDeptId,
                PerformanceCalibration::getEmployeeId, user);
        List<PerformanceCalibration> rows = calibrationMapper.selectList(wrapper);
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, String> cycleNames = cycleMapper.selectList(null).stream()
                .collect(Collectors.toMap(PerformanceCycle::getId, PerformanceCycle::getCycleName, (a, b) -> a));
        return rows.stream().map(c -> new ArchiveS2Dtos.CalibrationVO(
                c.getId(), c.getCycleId(), cycleNames.getOrDefault(c.getCycleId(), ""),
                c.getEmployeeId(), c.getEmployeeName(), c.getDeptId(),
                deptNames.getOrDefault(c.getDeptId(), ""),
                c.getBeforeScore(), c.getAfterScore(), c.getBeforeRating(), c.getAfterRating(),
                c.getAdjustReason(), c.getCalibrateTime())).toList();
    }

    @Transactional
    public Long createCalibration(ArchiveS2Dtos.CalibrationSaveRequest req, CurrentUser user) {
        PerformanceCycle cycle = requireCycle(req.cycleId());
        if (cycle.getStatus() != null && cycle.getStatus() == 4) {
            throw new BizException(400, "绩效周期已关闭，不能继续校准");
        }
        Employee employee = visibleEmployee(req.employeeId(), user);
        PerformanceRecord record = recordMapper.selectOne(Wrappers.<PerformanceRecord>lambdaQuery()
                .eq(PerformanceRecord::getEmployeeId, req.employeeId())
                .orderByDesc(PerformanceRecord::getPerfYear)
                .orderByDesc(PerformanceRecord::getId)
                .last("LIMIT 1"));
        if (record == null) {
            throw new BizException(400, "该员工暂无绩效记录，无法校准");
        }
        BigDecimal before = record.getScore() == null ? BigDecimal.ZERO : record.getScore();
        BigDecimal after = clamp(req.afterScore());

        PerformanceCalibration entity = new PerformanceCalibration();
        entity.setCycleId(req.cycleId());
        entity.setEmployeeId(employee.getId());
        entity.setEmployeeName(employee.getName());
        entity.setDeptId(employee.getDeptId());
        entity.setBeforeScore(before);
        entity.setAfterScore(after);
        entity.setBeforeRating(record.getRating());
        entity.setAfterRating(rating(after));
        entity.setAdjustReason(req.adjustReason());
        entity.setCalibratorId(user.id());
        entity.setCalibrateTime(LocalDateTime.now());
        calibrationMapper.insert(entity);

        // 校准结果回写绩效记录，保证页面口径一致
        record.setScore(after);
        record.setRating(rating(after));
        record.setComment(appendComment(record.getComment(), req.adjustReason()));
        recordMapper.updateById(record);
        return entity.getId();
    }

    private void refreshGoalCount(Long cycleId) {
        PerformanceCycle cycle = cycleMapper.selectById(cycleId);
        if (cycle == null) {
            return;
        }
        Long count = goalMapper.selectCount(Wrappers.<PerformanceGoal>lambdaQuery()
                .eq(PerformanceGoal::getCycleId, cycleId));
        cycle.setGoalCount(count == null ? 0 : count.intValue());
        cycleMapper.updateById(cycle);
    }

    private PerformanceCycle requireCycle(Long id) {
        PerformanceCycle cycle = cycleMapper.selectById(id);
        if (cycle == null) {
            throw new BizException(404, "绩效周期不存在");
        }
        return cycle;
    }

    private PerformanceGoal requireGoal(Long id, CurrentUser user) {
        PerformanceGoal goal = goalMapper.selectById(id);
        if (goal == null) {
            throw new BizException(404, "绩效目标不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(goal.getDeptId())) {
                throw new BizException(403, "无权访问其他部门绩效目标");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(goal.getEmployeeId()))) {
                throw new BizException(403, "无权访问他人绩效目标");
            }
        }
        return goal;
    }

    private Employee visibleEmployee(Long id, CurrentUser user) {
        Employee employee = employeeMapper.selectById(id);
        if (employee == null || (employee.getDeleted() != null && employee.getDeleted() == 1)) {
            throw new BizException(404, "员工不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1 && !user.deptId().equals(employee.getDeptId())) {
            throw new BizException(403, "无权操作其他部门员工");
        }
        return employee;
    }

    private BigDecimal clamp(BigDecimal score) {
        BigDecimal value = score == null ? BigDecimal.ZERO : score;
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            value = BigDecimal.ZERO;
        }
        if (value.compareTo(BigDecimal.valueOf(100)) > 0) {
            value = BigDecimal.valueOf(100);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private String rating(BigDecimal score) {
        BigDecimal v = score == null ? BigDecimal.ZERO : score;
        if (v.compareTo(BigDecimal.valueOf(90)) >= 0) {
            return "A";
        }
        if (v.compareTo(BigDecimal.valueOf(80)) >= 0) {
            return "A-";
        }
        if (v.compareTo(BigDecimal.valueOf(70)) >= 0) {
            return "B+";
        }
        if (v.compareTo(BigDecimal.valueOf(60)) >= 0) {
            return "B";
        }
        return "C";
    }

    private String appendComment(String origin, String reason) {
        String note = "校准调整：" + (StringUtils.hasText(reason) ? reason : "统一口径");
        return StringUtils.hasText(origin) ? origin + "；" + note : note;
    }
}
