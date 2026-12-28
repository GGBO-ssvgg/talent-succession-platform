package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.succession.dto.SuccessionExtDtos;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.entity.SuccessionPlan;
import com.tp.succession.entity.SuccessionPlanCandidate;
import com.tp.succession.entity.SuccessionReadinessSnapshot;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.succession.mapper.SuccessionPlanCandidateMapper;
import com.tp.succession.mapper.SuccessionPlanMapper;
import com.tp.succession.mapper.SuccessionReadinessSnapshotMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 年度继任计划：计划维护、候选生成、就绪度计算与快照。 */
@Service
public class SuccessionPlanService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final SuccessionPlanMapper planMapper;
    private final SuccessionPlanCandidateMapper planCandidateMapper;
    private final SuccessionReadinessSnapshotMapper snapshotMapper;
    private final SuccessionCandidateMapper candidateMapper;
    private final KeyPositionMapper keyPositionMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;

    public SuccessionPlanService(SuccessionPlanMapper planMapper,
                                 SuccessionPlanCandidateMapper planCandidateMapper,
                                 SuccessionReadinessSnapshotMapper snapshotMapper,
                                 SuccessionCandidateMapper candidateMapper,
                                 KeyPositionMapper keyPositionMapper,
                                 DepartmentMapper departmentMapper,
                                 EmployeeMapper employeeMapper,
                                 PositionMapper positionMapper) {
        this.planMapper = planMapper;
        this.planCandidateMapper = planCandidateMapper;
        this.snapshotMapper = snapshotMapper;
        this.candidateMapper = candidateMapper;
        this.keyPositionMapper = keyPositionMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
    }

    public PageResult<SuccessionExtDtos.PlanVO> page(long pageNo, long pageSize, String keyword,
                                                     Integer year, Integer status, Long deptId,
                                                     CurrentUser user) {
        var wrapper = Wrappers.<SuccessionPlan>lambdaQuery()
                .like(StringUtils.hasText(keyword), SuccessionPlan::getPlanName, keyword)
                .eq(year != null, SuccessionPlan::getYear, year)
                .eq(status != null, SuccessionPlan::getStatus, status)
                .eq(deptId != null, SuccessionPlan::getDeptId, deptId)
                .orderByDesc(SuccessionPlan::getYear)
                .orderByDesc(SuccessionPlan::getId);
        ScopeHelper.apply(wrapper, SuccessionPlan::getDeptId, null, user);
        Page<SuccessionPlan> page = planMapper.selectPage(
                new Page<>(Math.max(pageNo, 1), Math.min(Math.max(pageSize, 1), 100)), wrapper);
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    public SuccessionExtDtos.PlanVO detail(Long id, CurrentUser user) {
        SuccessionPlan plan = requireVisible(id, user);
        return toVOs(List.of(plan)).get(0);
    }

    @Transactional
    public Long save(Long id, SuccessionExtDtos.PlanSaveRequest req, CurrentUser user) {
        if (!StringUtils.hasText(req.planName())) {
            throw new BizException(400, "计划名称不能为空");
        }
        if (req.deptId() == null) {
            throw new BizException(400, "请选择计划归属部门");
        }
        if (user.dataScope() != null && user.dataScope() != 1 && !req.deptId().equals(user.deptId())) {
            throw new BizException(403, "只能创建本部门计划");
        }
        SuccessionPlan plan = id == null ? new SuccessionPlan() : requireVisible(id, user);
        plan.setPlanName(req.planName());
        plan.setYear(req.year() == null ? LocalDate.now().getYear() : req.year());
        plan.setDeptId(req.deptId());
        plan.setKeyPositionId(req.keyPositionId());
        plan.setTargetNum(req.targetNum() == null ? 1 : req.targetNum());
        plan.setOwnerId(req.ownerId() == null ? user.id() : req.ownerId());
        plan.setRemark(req.remark());
        if (id == null) {
            plan.setPlanNo("JHRC" + plan.getYear()
                    + LocalDate.now().format(DateTimeFormatter.ofPattern("MMdd"))
                    + String.format("%03d", (planMapper.selectCount(null) + 1) % 1000));
            plan.setStatus(0);
            plan.setReadyNum(0);
            plan.setAchievementRate(BigDecimal.ZERO);
            planMapper.insert(plan);
        } else {
            planMapper.updateById(plan);
        }
        recalc(plan);
        return plan.getId();
    }

    @Transactional
    public int generate(Long id, CurrentUser user) {
        SuccessionPlan plan = requireVisible(id, user);
        if (plan.getKeyPositionId() == null) {
            throw new BizException(400, "计划未关联关键岗位，无法生成候选");
        }
        List<SuccessionCandidate> source = candidateMapper.selectList(Wrappers.<SuccessionCandidate>lambdaQuery()
                .eq(SuccessionCandidate::getKeyPositionId, plan.getKeyPositionId())
                .eq(SuccessionCandidate::getStatus, 1)
                .orderByDesc(SuccessionCandidate::getTotalScore));
        int inserted = 0;
        for (SuccessionCandidate c : source) {
            SuccessionPlanCandidate exists = planCandidateMapper.selectOne(
                    Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                            .eq(SuccessionPlanCandidate::getPlanId, id)
                            .eq(SuccessionPlanCandidate::getEmployeeId, c.getCandidateId()));
            if (exists != null) {
                continue;
            }
            SuccessionPlanCandidate item = new SuccessionPlanCandidate();
            item.setPlanId(id);
            item.setEmployeeId(c.getCandidateId());
            item.setDeptId(c.getDeptId());
            item.setReadiness(c.getReadiness());
            item.setReadinessScore(c.getTotalScore());
            item.setStatus(c.getReadiness() != null && "IMMEDIATE".equals(c.getReadiness()) ? 3 : 1);
            item.setActionPlan(actionPlan(c.getReadiness()));
            item.setTargetDate(targetDate(c.getReadiness()));
            item.setRemark(c.getReason());
            planCandidateMapper.insert(item);
            inserted++;
        }
        recalc(plan);
        return inserted;
    }

    @Transactional
    public void publish(Long id, CurrentUser user) {
        SuccessionPlan plan = requireVisible(id, user);
        long count = planCandidateMapper.selectCount(Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                .eq(SuccessionPlanCandidate::getPlanId, id));
        if (count == 0) {
            throw new BizException(400, "计划尚无候选，不能发布");
        }
        plan.setStatus(1);
        planMapper.updateById(plan);
    }

    public List<SuccessionExtDtos.PlanCandidateVO> candidates(Long planId, CurrentUser user) {
        requireVisible(planId, user);
        List<SuccessionPlanCandidate> rows = planCandidateMapper.selectList(
                Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                        .eq(SuccessionPlanCandidate::getPlanId, planId)
                        .orderByAsc(SuccessionPlanCandidate::getStatus)
                        .orderByDesc(SuccessionPlanCandidate::getReadinessScore));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        rows.stream().map(SuccessionPlanCandidate::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, String> positionNames = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName, (a, b) -> a));
        return rows.stream().map(r -> {
            Employee e = employees.get(r.getEmployeeId());
            return new SuccessionExtDtos.PlanCandidateVO(
                    r.getId(), r.getPlanId(), r.getEmployeeId(),
                    e == null ? "" : e.getName(), e == null ? "" : e.getEmployeeNo(),
                    r.getDeptId(), deptNames.getOrDefault(r.getDeptId(), ""),
                    e == null ? "" : positionNames.getOrDefault(e.getPositionId(), ""),
                    r.getReadiness(), r.getReadinessScore(), r.getActionPlan(), r.getTargetDate(),
                    r.getStatus(), r.getRemark());
        }).toList();
    }

    @Transactional
    public void updateCandidate(Long planId, Long candidateId, SuccessionExtDtos.CandidateUpdateRequest req,
                                CurrentUser user) {
        requireVisible(planId, user);
        SuccessionPlanCandidate item = planCandidateMapper.selectById(candidateId);
        if (item == null || !planId.equals(item.getPlanId())) {
            throw new BizException(404, "计划候选不存在");
        }
        if (StringUtils.hasText(req.readiness())) {
            item.setReadiness(req.readiness());
        }
        if (req.readinessScore() != null) {
            item.setReadinessScore(req.readinessScore());
        }
        item.setActionPlan(req.actionPlan());
        item.setTargetDate(req.targetDate());
        if (req.status() != null) {
            item.setStatus(req.status());
        }
        item.setRemark(req.remark());
        planCandidateMapper.updateById(item);
        recalc(requireVisible(planId, user));
    }

    public SuccessionExtDtos.ReadinessVO readiness(Long planId, CurrentUser user) {
        SuccessionPlan plan = requireVisible(planId, user);
        List<SuccessionPlanCandidate> rows = planCandidateMapper.selectList(
                Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                        .eq(SuccessionPlanCandidate::getPlanId, planId));
        return buildReadiness(plan, rows, snapshotTrend(planId));
    }

    @Transactional
    public SuccessionExtDtos.ReadinessVO snapshot(Long planId, CurrentUser user) {
        SuccessionPlan plan = requireVisible(planId, user);
        List<SuccessionPlanCandidate> rows = planCandidateMapper.selectList(
                Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                        .eq(SuccessionPlanCandidate::getPlanId, planId));
        SuccessionExtDtos.ReadinessVO vo = buildReadiness(plan, rows, snapshotTrend(planId));

        SuccessionReadinessSnapshot snapshot = new SuccessionReadinessSnapshot();
        snapshot.setPlanId(planId);
        snapshot.setDeptId(plan.getDeptId());
        snapshot.setSnapshotDate(LocalDate.now());
        snapshot.setCandidateTotal(vo.candidateTotal());
        snapshot.setReadyTotal(vo.readyNum());
        snapshot.setImmediateTotal(vo.immediateTotal());
        snapshot.setOneYearTotal(vo.oneYearTotal());
        snapshot.setTwoYearTotal(vo.twoYearTotal());
        snapshot.setAchievementRate(vo.achievementRate());
        snapshotMapper.insert(snapshot);
        return buildReadiness(plan, rows, snapshotTrend(planId));
    }

    private SuccessionExtDtos.ReadinessVO buildReadiness(SuccessionPlan plan, List<SuccessionPlanCandidate> rows,
                                                         List<SuccessionExtDtos.SnapshotPoint> trend) {
        int immediate = 0;
        int oneYear = 0;
        int twoYear = 0;
        int ready = 0;
        for (SuccessionPlanCandidate r : rows) {
            if (r.getStatus() != null && r.getStatus() == 4) {
                continue;
            }
            if (r.getStatus() != null && r.getStatus() == 3) {
                ready++;
            }
            if ("IMMEDIATE".equals(r.getReadiness())) {
                immediate++;
            } else if ("TWO_YEAR".equals(r.getReadiness())) {
                twoYear++;
            } else {
                oneYear++;
            }
        }
        int target = plan.getTargetNum() == null ? 1 : plan.getTargetNum();
        BigDecimal rate = target <= 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(ready).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(target), 2, RoundingMode.HALF_UP);
        if (rate.compareTo(HUNDRED) > 0) {
            rate = HUNDRED;
        }
        return new SuccessionExtDtos.ReadinessVO(plan.getId(), plan.getPlanName(), target, ready, rate,
                rows.size(), immediate, oneYear, twoYear, LocalDate.now(), trend);
    }

    private List<SuccessionExtDtos.SnapshotPoint> snapshotTrend(Long planId) {
        return snapshotMapper.selectList(Wrappers.<SuccessionReadinessSnapshot>lambdaQuery()
                        .eq(SuccessionReadinessSnapshot::getPlanId, planId)
                        .orderByAsc(SuccessionReadinessSnapshot::getSnapshotDate)
                        .last("LIMIT 12"))
                .stream().map(s -> new SuccessionExtDtos.SnapshotPoint(
                        s.getSnapshotDate(), s.getCandidateTotal(), s.getReadyTotal(),
                        s.getAchievementRate())).toList();
    }

    private void recalc(SuccessionPlan plan) {
        List<SuccessionPlanCandidate> rows = planCandidateMapper.selectList(
                Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                        .eq(SuccessionPlanCandidate::getPlanId, plan.getId()));
        int ready = (int) rows.stream().filter(r -> r.getStatus() != null && r.getStatus() == 3).count();
        int target = plan.getTargetNum() == null ? 1 : plan.getTargetNum();
        BigDecimal rate = target <= 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(ready).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(target), 2, RoundingMode.HALF_UP);
        if (rate.compareTo(HUNDRED) > 0) {
            rate = HUNDRED;
        }
        plan.setReadyNum(ready);
        plan.setAchievementRate(rate);
        planMapper.updateById(plan);
    }

    private String actionPlan(String readiness) {
        if ("IMMEDIATE".equals(readiness)) {
            return "即时可接任：安排影子交接与关键项目共担";
        }
        if ("TWO_YEAR".equals(readiness)) {
            return "两年就绪：系统培养 + 跨部门轮岗 + 导师带教";
        }
        return "一年就绪：岗位轮换 + 专项训练 + 季度复盘";
    }

    private LocalDate targetDate(String readiness) {
        LocalDate today = LocalDate.now();
        if ("IMMEDIATE".equals(readiness)) {
            return today.plusDays(30);
        }
        if ("TWO_YEAR".equals(readiness)) {
            return today.plusYears(2);
        }
        return today.plusYears(1);
    }

    private SuccessionPlan requireVisible(Long id, CurrentUser user) {
        SuccessionPlan plan = planMapper.selectById(id);
        if (plan == null) {
            throw new BizException(404, "继任计划不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(plan.getDeptId())) {
                throw new BizException(403, "无权访问其他部门计划");
            }
            if (user.dataScope() == 3) {
                throw new BizException(403, "无权访问计划");
            }
        }
        return plan;
    }

    private List<SuccessionExtDtos.PlanVO> toVOs(List<SuccessionPlan> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, Long> positionIds = keyPositionMapper.selectBatchIds(
                        rows.stream().map(SuccessionPlan::getKeyPositionId)
                                .filter(java.util.Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(KeyPosition::getId, KeyPosition::getPositionId, (a, b) -> a));
        Map<Long, String> positionNames = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName, (a, b) -> a));
        Map<Long, Long> counts = new HashMap<>();
        planCandidateMapper.selectList(Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                        .in(SuccessionPlanCandidate::getPlanId, rows.stream().map(SuccessionPlan::getId).toList()))
                .forEach(c -> counts.merge(c.getPlanId(), 1L, Long::sum));
        return rows.stream().map(p -> new SuccessionExtDtos.PlanVO(
                p.getId(), p.getPlanNo(), p.getPlanName(), p.getYear(), p.getDeptId(),
                deptNames.getOrDefault(p.getDeptId(), ""), p.getKeyPositionId(),
                positionNames.getOrDefault(positionIds.get(p.getKeyPositionId()), ""),
                p.getTargetNum(), p.getReadyNum(), p.getAchievementRate(), p.getStatus(),
                p.getOwnerId(), p.getRemark(), counts.getOrDefault(p.getId(), 0L).intValue(),
                p.getUpdateTime())).toList();
    }
}
