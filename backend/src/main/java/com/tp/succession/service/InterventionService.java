package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.succession.dto.SuccessionExtDtos;
import com.tp.succession.entity.ChurnFollowUp;
import com.tp.succession.entity.ChurnIntervention;
import com.tp.succession.entity.ChurnWarning;
import com.tp.succession.entity.RetentionMeasure;
import com.tp.succession.mapper.ChurnFollowUpMapper;
import com.tp.succession.mapper.ChurnInterventionMapper;
import com.tp.succession.mapper.ChurnWarningMapper;
import com.tp.succession.mapper.RetentionMeasureMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 留人干预闭环：措施库 → 干预任务 → 30/60/90 天跟进 → 效果评估。 */
@Service
public class InterventionService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final RetentionMeasureMapper measureMapper;
    private final ChurnInterventionMapper interventionMapper;
    private final ChurnFollowUpMapper followUpMapper;
    private final ChurnWarningMapper warningMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;

    public InterventionService(RetentionMeasureMapper measureMapper,
                               ChurnInterventionMapper interventionMapper,
                               ChurnFollowUpMapper followUpMapper,
                               ChurnWarningMapper warningMapper,
                               DepartmentMapper departmentMapper,
                               EmployeeMapper employeeMapper) {
        this.measureMapper = measureMapper;
        this.interventionMapper = interventionMapper;
        this.followUpMapper = followUpMapper;
        this.warningMapper = warningMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
    }

    public List<SuccessionExtDtos.MeasureVO> measures() {
        return measureMapper.selectList(Wrappers.<RetentionMeasure>lambdaQuery()
                        .orderByAsc(RetentionMeasure::getMeasureType)
                        .orderByAsc(RetentionMeasure::getMeasureCode))
                .stream().map(m -> new SuccessionExtDtos.MeasureVO(
                        m.getId(), m.getMeasureCode(), m.getMeasureName(), m.getMeasureType(),
                        m.getCostEstimate(), m.getDurationDays(), m.getDescription(), m.getStatus())).toList();
    }

    @Transactional
    public Long saveMeasure(Long id, SuccessionExtDtos.MeasureSaveRequest req) {
        if (!StringUtils.hasText(req.measureCode()) || !StringUtils.hasText(req.measureName())) {
            throw new BizException(400, "措施编码与名称不能为空");
        }
        RetentionMeasure measure = id == null ? new RetentionMeasure() : measureMapper.selectById(id);
        if (measure == null) {
            throw new BizException(404, "留人措施不存在");
        }
        measure.setMeasureCode(req.measureCode());
        measure.setMeasureName(req.measureName());
        measure.setMeasureType(StringUtils.hasText(req.measureType()) ? req.measureType() : "DEVELOP");
        measure.setCostEstimate(req.costEstimate() == null ? BigDecimal.ZERO : req.costEstimate());
        measure.setDurationDays(req.durationDays() == null ? 30 : req.durationDays());
        measure.setDescription(req.description());
        measure.setStatus(req.status() == null ? 1 : req.status());
        if (id == null) {
            measureMapper.insert(measure);
        } else {
            measureMapper.updateById(measure);
        }
        return measure.getId();
    }

    public PageResult<SuccessionExtDtos.InterventionVO> page(long pageNo, long pageSize, String keyword,
                                                             Integer status, Long deptId, CurrentUser user) {
        var wrapper = Wrappers.<ChurnIntervention>lambdaQuery()
                .like(StringUtils.hasText(keyword), ChurnIntervention::getMeasureName, keyword)
                .eq(status != null, ChurnIntervention::getStatus, status)
                .eq(deptId != null, ChurnIntervention::getDeptId, deptId)
                .orderByDesc(ChurnIntervention::getId);
        ScopeHelper.apply(wrapper, ChurnIntervention::getDeptId, ChurnIntervention::getEmployeeId, user);
        Page<ChurnIntervention> page = interventionMapper.selectPage(
                new Page<>(Math.max(pageNo, 1), Math.min(Math.max(pageSize, 1), 100)), wrapper);
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    @Transactional
    public Long create(SuccessionExtDtos.InterventionCreateRequest req, CurrentUser user) {
        ChurnWarning warning = req.warningId() == null ? null : warningMapper.selectById(req.warningId());
        Long employeeId = req.employeeId() != null ? req.employeeId()
                : (warning == null ? null : warning.getEmployeeId());
        if (employeeId == null) {
            throw new BizException(400, "请选择干预员工或关联预警");
        }
        Employee employee = employeeMapper.selectById(employeeId);
        if (employee == null) {
            throw new BizException(404, "员工不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !employee.getDeptId().equals(user.deptId())) {
            throw new BizException(403, "只能干预本部门员工");
        }
        RetentionMeasure measure = measureMapper.selectById(req.measureId());
        if (measure == null) {
            throw new BizException(404, "留人措施不存在");
        }
        ChurnIntervention it = new ChurnIntervention();
        it.setInterventionNo("YG" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%02d", ThreadLocalRandom.current().nextInt(100)));
        it.setWarningId(req.warningId());
        it.setEmployeeId(employeeId);
        it.setDeptId(employee.getDeptId());
        it.setMeasureId(measure.getId());
        it.setMeasureName(measure.getMeasureName());
        it.setRiskScoreBefore(warning != null && warning.getRiskScore() != null
                ? warning.getRiskScore() : latestRisk(employeeId));
        it.setOwnerId(req.ownerId() == null ? user.id() : req.ownerId());
        it.setStartDate(req.startDate() == null ? LocalDate.now() : req.startDate());
        it.setPlanEndDate(req.planEndDate() == null
                ? it.getStartDate().plusDays(measure.getDurationDays() == null ? 30 : measure.getDurationDays())
                : req.planEndDate());
        it.setStatus(0);
        it.setRemark(req.remark());
        interventionMapper.insert(it);
        if (warning != null) {
            warning.setHandleStatus(1);
            warningMapper.updateById(warning);
        }
        return it.getId();
    }

    public List<SuccessionExtDtos.FollowUpVO> followUps(Long interventionId, CurrentUser user) {
        requireVisible(interventionId, user);
        return followUpMapper.selectList(Wrappers.<ChurnFollowUp>lambdaQuery()
                        .eq(ChurnFollowUp::getInterventionId, interventionId)
                        .orderByAsc(ChurnFollowUp::getFollowDay))
                .stream().map(f -> new SuccessionExtDtos.FollowUpVO(
                        f.getId(), f.getInterventionId(), f.getFollowDay(), f.getFollowDate(),
                        f.getRiskScore(), f.getEffectDesc(), f.getOperatorId(), f.getRemark())).toList();
    }

    @Transactional
    public void addFollowUp(Long id, SuccessionExtDtos.FollowUpRequest req, CurrentUser user) {
        ChurnIntervention it = requireVisible(id, user);
        if (it.getStatus() != null && it.getStatus() != 0) {
            throw new BizException(400, "干预已结束，不能再追加跟进");
        }
        if (req.followDay() == null || req.followDay() <= 0) {
            throw new BizException(400, "请填写跟进观察点（30/60/90 天）");
        }
        ChurnFollowUp follow = new ChurnFollowUp();
        follow.setInterventionId(id);
        follow.setFollowDay(req.followDay());
        follow.setFollowDate(req.followDate() == null ? LocalDate.now() : req.followDate());
        follow.setRiskScore(req.riskScore() == null ? BigDecimal.ZERO : req.riskScore());
        follow.setEffectDesc(req.effectDesc());
        follow.setOperatorId(user.id());
        follow.setRemark(req.remark());
        followUpMapper.insert(follow);

        it.setRiskScoreAfter(follow.getRiskScore());
        it.setEffectRate(effectRate(it.getRiskScoreBefore(), follow.getRiskScore()));
        interventionMapper.updateById(it);
    }

    @Transactional
    public void close(Long id, CurrentUser user) {
        ChurnIntervention it = requireVisible(id, user);
        if (it.getStatus() != null && it.getStatus() != 0) {
            return;
        }
        List<ChurnFollowUp> follows = followUpMapper.selectList(Wrappers.<ChurnFollowUp>lambdaQuery()
                .eq(ChurnFollowUp::getInterventionId, id)
                .orderByDesc(ChurnFollowUp::getFollowDay)
                .last("LIMIT 1"));
        if (!follows.isEmpty()) {
            it.setRiskScoreAfter(follows.get(0).getRiskScore());
            it.setEffectRate(effectRate(it.getRiskScoreBefore(), follows.get(0).getRiskScore()));
        }
        it.setStatus(1);
        it.setCloseTime(LocalDateTime.now());
        interventionMapper.updateById(it);
    }

    public SuccessionExtDtos.EffectSummary effect(CurrentUser user) {
        var wrapper = Wrappers.<ChurnIntervention>lambdaQuery();
        ScopeHelper.apply(wrapper, ChurnIntervention::getDeptId, ChurnIntervention::getEmployeeId, user);
        List<ChurnIntervention> rows = interventionMapper.selectList(wrapper);
        long ongoing = rows.stream().filter(i -> i.getStatus() != null && i.getStatus() == 0).count();
        long completed = rows.stream().filter(i -> i.getStatus() != null && i.getStatus() == 1).count();
        long terminated = rows.stream().filter(i -> i.getStatus() != null && i.getStatus() == 2).count();
        long improved = rows.stream().filter(i -> i.getEffectRate() != null
                && i.getEffectRate().compareTo(BigDecimal.ZERO) > 0).count();
        long worsened = rows.stream().filter(i -> i.getEffectRate() != null
                && i.getEffectRate().compareTo(BigDecimal.ZERO) < 0).count();
        long unchanged = rows.stream().filter(i -> i.getEffectRate() != null
                && i.getEffectRate().compareTo(BigDecimal.ZERO) == 0).count();
        BigDecimal avg = BigDecimal.ZERO;
        List<ChurnIntervention> measured = rows.stream()
                .filter(i -> i.getEffectRate() != null).toList();
        if (!measured.isEmpty()) {
            avg = measured.stream().map(ChurnIntervention::getEffectRate)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(measured.size()), 2, RoundingMode.HALF_UP);
        }
        return new SuccessionExtDtos.EffectSummary(rows.size(), ongoing, completed, terminated, avg,
                improved, unchanged, worsened);
    }

    private BigDecimal effectRate(BigDecimal before, BigDecimal after) {
        if (before == null || before.compareTo(BigDecimal.ZERO) <= 0 || after == null) {
            return null;
        }
        BigDecimal rate = before.subtract(after).multiply(HUNDRED)
                .divide(before, 2, RoundingMode.HALF_UP);
        if (rate.compareTo(BigDecimal.valueOf(-100)) < 0) {
            return BigDecimal.valueOf(-100);
        }
        return rate;
    }

    private BigDecimal latestRisk(Long employeeId) {
        List<ChurnWarning> warnings = warningMapper.selectList(Wrappers.<ChurnWarning>lambdaQuery()
                .eq(ChurnWarning::getEmployeeId, employeeId)
                .orderByDesc(ChurnWarning::getWarningTime)
                .last("LIMIT 1"));
        return warnings.isEmpty() || warnings.get(0).getRiskScore() == null
                ? BigDecimal.ZERO : warnings.get(0).getRiskScore();
    }

    private ChurnIntervention requireVisible(Long id, CurrentUser user) {
        ChurnIntervention it = interventionMapper.selectById(id);
        if (it == null) {
            throw new BizException(404, "干预任务不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(it.getDeptId())) {
                throw new BizException(403, "无权处理其他部门干预");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(it.getEmployeeId()))) {
                throw new BizException(403, "无权处理他人干预");
            }
        }
        return it;
    }

    private List<SuccessionExtDtos.InterventionVO> toVOs(List<ChurnIntervention> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        rows.stream().map(ChurnIntervention::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, Long> followCounts = new HashMap<>();
        followUpMapper.selectList(Wrappers.<ChurnFollowUp>lambdaQuery()
                        .in(ChurnFollowUp::getInterventionId,
                                rows.stream().map(ChurnIntervention::getId).toList()))
                .forEach(f -> followCounts.merge(f.getInterventionId(), 1L, Long::sum));
        return rows.stream().map(i -> {
            Employee e = employees.get(i.getEmployeeId());
            return new SuccessionExtDtos.InterventionVO(
                    i.getId(), i.getInterventionNo(), i.getWarningId(), i.getEmployeeId(),
                    e == null ? "" : e.getName(), e == null ? "" : e.getEmployeeNo(),
                    i.getDeptId(), deptNames.getOrDefault(i.getDeptId(), ""), i.getMeasureId(),
                    i.getMeasureName(), i.getRiskScoreBefore(), i.getRiskScoreAfter(), i.getEffectRate(),
                    i.getOwnerId(), i.getStartDate(), i.getPlanEndDate(), i.getStatus(),
                    i.getCloseTime(), i.getRemark(), followCounts.getOrDefault(i.getId(), 0L).intValue(),
                    i.getCreateTime());
        }).toList();
    }
}
