package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.succession.dto.SuccessionS2Dtos;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.entity.TalentPool;
import com.tp.succession.entity.TalentPoolMember;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.succession.mapper.TalentPoolMapper;
import com.tp.succession.mapper.TalentPoolMemberMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 分层人才池：定义、成员进出、规则自动入池。 */
@Service
public class TalentPoolS2Service {

    private static final Map<String, String> TYPES = Map.of(
            "HIPO", "高潜池",
            "KEY_POS", "关键岗池",
            "BACKUP", "后备池");

    private final TalentPoolMapper poolMapper;
    private final TalentPoolMemberMapper memberMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final PerformanceRecordMapper performanceMapper;
    private final KeyPositionMapper keyPositionMapper;
    private final SuccessionCandidateMapper candidateMapper;

    public TalentPoolS2Service(TalentPoolMapper poolMapper,
                               TalentPoolMemberMapper memberMapper,
                               EmployeeMapper employeeMapper,
                               PositionMapper positionMapper,
                               DepartmentMapper departmentMapper,
                               PotentialAssessmentMapper potentialMapper,
                               PerformanceRecordMapper performanceMapper,
                               KeyPositionMapper keyPositionMapper,
                               SuccessionCandidateMapper candidateMapper) {
        this.poolMapper = poolMapper;
        this.memberMapper = memberMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.potentialMapper = potentialMapper;
        this.performanceMapper = performanceMapper;
        this.keyPositionMapper = keyPositionMapper;
        this.candidateMapper = candidateMapper;
    }

    public List<SuccessionS2Dtos.PoolVO> pools(CurrentUser user) {
        List<TalentPool> pools = poolMapper.selectList(Wrappers.<TalentPool>lambdaQuery()
                .orderByAsc(TalentPool::getPoolType).orderByAsc(TalentPool::getId));
        Map<Long, Long> counts = scopedMembers(user).stream()
                .filter(m -> m.getStatus() != null && m.getStatus() == 1)
                .collect(Collectors.groupingBy(TalentPoolMember::getPoolId, Collectors.counting()));
        return pools.stream().map(p -> toVO(p, counts.getOrDefault(p.getId(),
                (long) (p.getMemberCount() == null ? 0 : p.getMemberCount())))).toList();
    }

    @Transactional
    public Long savePool(Long id, SuccessionS2Dtos.PoolSaveRequest req) {
        if (!TYPES.containsKey(req.poolType())) {
            throw new BizException(400, "不支持的人才池类型");
        }
        TalentPool codeOwner = poolMapper.selectOne(Wrappers.<TalentPool>lambdaQuery()
                .eq(TalentPool::getPoolCode, req.poolCode().trim()));
        if (codeOwner != null && !codeOwner.getId().equals(id)) {
            throw new BizException(2003, "人才池编码已存在");
        }
        TalentPool pool = id == null ? new TalentPool() : requirePool(id);
        pool.setPoolCode(req.poolCode().trim());
        pool.setPoolName(req.poolName().trim());
        pool.setPoolType(req.poolType());
        pool.setDescription(req.description());
        pool.setCriteriaDesc(req.criteriaDesc());
        pool.setTargetSize(req.targetSize() == null ? 40 : req.targetSize());
        pool.setStatus(req.status() == null ? 1 : req.status());
        if (id == null) {
            pool.setMemberCount(0);
            poolMapper.insert(pool);
        } else {
            poolMapper.updateById(pool);
        }
        return pool.getId();
    }

    public SuccessionS2Dtos.PoolDetailVO detail(Long poolId, CurrentUser user) {
        TalentPool pool = requirePool(poolId);
        List<TalentPoolMember> members = scopedMemberList(poolId, user);
        long active = members.stream().filter(m -> m.getStatus() != null && m.getStatus() == 1).count();
        BigDecimal avgPotential = average(members, true);
        BigDecimal avgPerformance = average(members, false);
        long immediate = members.stream().filter(m -> "IMMEDIATE".equals(m.getReadiness())).count();
        long oneYear = members.stream().filter(m -> "ONE_YEAR".equals(m.getReadiness())).count();
        long twoYear = members.stream().filter(m -> "TWO_YEAR".equals(m.getReadiness())).count();
        return new SuccessionS2Dtos.PoolDetailVO(toVO(pool, active), active, avgPotential, avgPerformance,
                immediate, oneYear, twoYear);
    }

    public PageResult<SuccessionS2Dtos.PoolMemberVO> members(Long poolId,
                                                             SuccessionS2Dtos.PoolMemberQuery q,
                                                             CurrentUser user) {
        requirePool(poolId);
        var wrapper = Wrappers.<TalentPoolMember>lambdaQuery()
                .eq(TalentPoolMember::getPoolId, poolId)
                .eq(StringUtils.hasText(q.getReadiness()), TalentPoolMember::getReadiness, q.getReadiness())
                .eq(q.getStatus() != null, TalentPoolMember::getStatus, q.getStatus())
                .like(StringUtils.hasText(q.getKeyword()), TalentPoolMember::getEmployeeName, q.getKeyword())
                .orderByAsc(TalentPoolMember::getStatus)
                .orderByDesc(TalentPoolMember::getMatchScore)
                .orderByAsc(TalentPoolMember::getId);
        ScopeHelper.apply(wrapper, TalentPoolMember::getDeptId, TalentPoolMember::getEmployeeId, user);
        Page<TalentPoolMember> page = memberMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);

        Map<Long, Employee> employees = page.getRecords().isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(page.getRecords().stream()
                        .map(TalentPoolMember::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        Map<Long, String> deptNames = departmentNames();

        return PageResult.of(page, page.getRecords().stream().map(m -> {
            Employee emp = employees.get(m.getEmployeeId());
            Position pos = emp == null ? null : positions.get(emp.getPositionId());
            return new SuccessionS2Dtos.PoolMemberVO(
                    m.getId(), m.getPoolId(), m.getEmployeeId(), emp == null ? "" : emp.getEmployeeNo(),
                    m.getEmployeeName(), m.getDeptId(), deptNames.getOrDefault(m.getDeptId(), ""),
                    pos == null ? "" : pos.getPositionName(), m.getSource(), m.getMatchScore(),
                    m.getPotentialScore(), m.getPerformanceScore(), m.getReadiness(), m.getInReason(),
                    m.getInDate(), m.getStatus(), m.getOutDate(), m.getOutReason());
        }).toList());
    }

    @Transactional
    public Long addMember(Long poolId, SuccessionS2Dtos.MemberAddRequest req, CurrentUser user) {
        TalentPool pool = requirePool(poolId);
        Employee employee = visibleEmployee(req.employeeId(), user);
        TalentPoolMember exists = memberMapper.selectOne(Wrappers.<TalentPoolMember>lambdaQuery()
                .eq(TalentPoolMember::getPoolId, poolId)
                .eq(TalentPoolMember::getEmployeeId, employee.getId())
                .eq(TalentPoolMember::getStatus, 1)
                .last("LIMIT 1"));
        if (exists != null) {
            throw new BizException(2003, "该员工已在池中");
        }
        BigDecimal potential = latestPotential(employee.getId());
        BigDecimal performance = latestPerformance(employee.getId());
        TalentPoolMember member = new TalentPoolMember();
        member.setPoolId(poolId);
        member.setEmployeeId(employee.getId());
        member.setDeptId(employee.getDeptId());
        member.setEmployeeName(employee.getName());
        member.setSource("MANUAL");
        member.setPotentialScore(potential);
        member.setPerformanceScore(performance);
        member.setMatchScore(matchScore(pool.getPoolType(), potential, performance));
        member.setReadiness(readiness(pool.getPoolType(), potential, performance));
        member.setInReason(StringUtils.hasText(req.inReason()) ? req.inReason() : "手工加入人才池");
        member.setInDate(LocalDate.now());
        member.setStatus(1);
        memberMapper.insert(member);
        refreshCount(poolId);
        return member.getId();
    }

    @Transactional
    public void removeMember(Long poolId, Long memberId, CurrentUser user) {
        requirePool(poolId);
        TalentPoolMember member = memberMapper.selectById(memberId);
        if (member == null || !member.getPoolId().equals(poolId)) {
            throw new BizException(404, "池成员不存在");
        }
        checkMemberScope(member, user);
        if (member.getStatus() != null && member.getStatus() == 2) {
            throw new BizException(400, "该成员已出池");
        }
        member.setStatus(2);
        member.setOutDate(LocalDate.now());
        member.setOutReason("手工出池");
        memberMapper.updateById(member);
        refreshCount(poolId);
    }

    /** 按池类型规则自动补足成员，只补到 target_size。 */
    @Transactional
    public SuccessionS2Dtos.PoolCalcResult calc(Long poolId, CurrentUser user) {
        TalentPool pool = requirePool(poolId);
        Long activeCount = memberMapper.selectCount(Wrappers.<TalentPoolMember>lambdaQuery()
                .eq(TalentPoolMember::getPoolId, poolId)
                .eq(TalentPoolMember::getStatus, 1));
        int active = activeCount == null ? 0 : activeCount.intValue();
        int target = pool.getTargetSize() == null ? 40 : pool.getTargetSize();
        int need = Math.max(0, target - active);
        if (need == 0) {
            return new SuccessionS2Dtos.PoolCalcResult(0, active, "人才池已满，无需补充");
        }

        Map<Long, BigDecimal> potentialMap = latestPotentialMap();
        Map<Long, BigDecimal> perfMap = latestPerformanceMap();
        List<Candidate> candidates = switch (pool.getPoolType()) {
            case "HIPO" -> hipoCandidates(potentialMap, perfMap);
            case "KEY_POS" -> keyPositionCandidates(potentialMap, perfMap);
            case "BACKUP" -> backupCandidates(potentialMap, perfMap);
            default -> List.of();
        };
        // 非全量范围只补本部门员工
        if (user.dataScope() != null && user.dataScope() != 1) {
            candidates = candidates.stream()
                    .filter(c -> Objects.equals(c.employee.getDeptId(), user.deptId()))
                    .toList();
        }

        Map<Long, TalentPoolMember> existing = memberMapper.selectList(Wrappers.<TalentPoolMember>lambdaQuery()
                        .eq(TalentPoolMember::getPoolId, poolId))
                .stream().collect(Collectors.toMap(TalentPoolMember::getEmployeeId, m -> m, (a, b) -> a));

        int added = 0;
        for (Candidate candidate : candidates) {
            if (added >= need) {
                break;
            }
            TalentPoolMember old = existing.get(candidate.employee.getId());
            if (old != null && old.getStatus() != null && old.getStatus() == 1) {
                continue;
            }
            TalentPoolMember member = old == null ? new TalentPoolMember() : old;
            member.setPoolId(poolId);
            member.setEmployeeId(candidate.employee.getId());
            member.setDeptId(candidate.employee.getDeptId());
            member.setEmployeeName(candidate.employee.getName());
            member.setSource("RULE");
            member.setPotentialScore(candidate.potential);
            member.setPerformanceScore(candidate.performance);
            member.setMatchScore(candidate.match);
            member.setReadiness(candidate.readiness);
            member.setInReason(candidate.inReason);
            member.setInDate(LocalDate.now());
            member.setOutDate(null);
            member.setOutReason(null);
            member.setStatus(1);
            if (old == null) {
                memberMapper.insert(member);
            } else {
                memberMapper.updateById(member);
            }
            added++;
        }
        refreshCount(poolId);
        int total = active + added;
        return new SuccessionS2Dtos.PoolCalcResult(added, total,
                "按规则补充 " + added + " 人，池内共 " + total + " 人");
    }

    // ---------- 规则候选 ----------

    private List<Candidate> hipoCandidates(Map<Long, BigDecimal> potentialMap,
                                           Map<Long, BigDecimal> perfMap) {
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .ne(Employee::getStatus, 3));
        return employees.stream()
                .filter(e -> potentialMap.getOrDefault(e.getId(), BigDecimal.ZERO)
                        .compareTo(BigDecimal.valueOf(85)) >= 0)
                .map(e -> {
                    BigDecimal potential = potentialMap.getOrDefault(e.getId(), BigDecimal.ZERO);
                    BigDecimal perf = perfMap.getOrDefault(e.getId(), BigDecimal.valueOf(60));
                    return new Candidate(e, potential, perf, matchScore("HIPO", potential, perf),
                            readiness("HIPO", potential, perf), "高潜池自动入池：潜力 ≥85");
                })
                .sorted((a, b) -> b.potential().compareTo(a.potential()))
                .toList();
    }

    private List<Candidate> keyPositionCandidates(Map<Long, BigDecimal> potentialMap,
                                                  Map<Long, BigDecimal> perfMap) {
        List<Long> positionIds = keyPositionMapper.selectList(Wrappers.<KeyPosition>lambdaQuery()
                        .eq(KeyPosition::getStatus, 1))
                .stream().map(KeyPosition::getPositionId).toList();
        if (positionIds.isEmpty()) {
            return List.of();
        }
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .ne(Employee::getStatus, 3)
                .in(Employee::getPositionId, positionIds));
        return employees.stream()
                .map(e -> {
                    BigDecimal potential = potentialMap.getOrDefault(e.getId(), BigDecimal.ZERO);
                    BigDecimal perf = perfMap.getOrDefault(e.getId(), BigDecimal.valueOf(60));
                    return new Candidate(e, potential, perf, matchScore("KEY_POS", potential, perf),
                            readiness("KEY_POS", potential, perf), "关键岗池自动入池：关键岗位任职");
                })
                .sorted((a, b) -> b.match().compareTo(a.match()))
                .toList();
    }

    private List<Candidate> backupCandidates(Map<Long, BigDecimal> potentialMap,
                                             Map<Long, BigDecimal> perfMap) {
        List<SuccessionCandidate> candidates = candidateMapper.selectList(
                Wrappers.<SuccessionCandidate>lambdaQuery()
                        .eq(SuccessionCandidate::getStatus, 1)
                        .orderByDesc(SuccessionCandidate::getTotalScore));
        Map<Long, SuccessionCandidate> best = new LinkedHashMap<>();
        for (SuccessionCandidate candidate : candidates) {
            best.putIfAbsent(candidate.getCandidateId(), candidate);
        }
        List<Long> ids = new ArrayList<>(best.keySet());
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        return best.values().stream()
                .filter(c -> employees.containsKey(c.getCandidateId()))
                .map(c -> {
                    Employee employee = employees.get(c.getCandidateId());
                    BigDecimal potential = potentialMap.getOrDefault(employee.getId(),
                            c.getPotentialScore() == null ? BigDecimal.ZERO : c.getPotentialScore());
                    BigDecimal perf = perfMap.getOrDefault(employee.getId(), c.getPerfScore() == null
                            ? BigDecimal.ZERO : c.getPerfScore());
                    return new Candidate(employee, potential, perf,
                            c.getTotalScore() == null ? BigDecimal.ZERO : c.getTotalScore(),
                            c.getReadiness() == null ? "ONE_YEAR" : c.getReadiness(),
                            "后备池自动入池：继任候选综合分前列");
                }).toList();
    }

    private BigDecimal matchScore(String type, BigDecimal potential, BigDecimal performance) {
        if ("KEY_POS".equals(type)) {
            return potential.multiply(BigDecimal.valueOf(0.6))
                    .add(performance.multiply(BigDecimal.valueOf(0.4)))
                    .setScale(2, RoundingMode.HALF_UP);
        }
        return potential.setScale(2, RoundingMode.HALF_UP);
    }

    private String readiness(String type, BigDecimal potential, BigDecimal performance) {
        BigDecimal base = "KEY_POS".equals(type) ? performance : potential;
        if (base.compareTo(BigDecimal.valueOf(90)) >= 0) {
            return "IMMEDIATE";
        }
        return base.compareTo(BigDecimal.valueOf(80)) >= 0 ? "ONE_YEAR" : "TWO_YEAR";
    }

    private BigDecimal latestPotential(Long employeeId) {
        PotentialAssessment assessment = potentialMapper.selectOne(Wrappers.<PotentialAssessment>lambdaQuery()
                .eq(PotentialAssessment::getEmployeeId, employeeId)
                .orderByDesc(PotentialAssessment::getAssessYear)
                .orderByDesc(PotentialAssessment::getId)
                .last("LIMIT 1"));
        return assessment == null || assessment.getTotalScore() == null
                ? BigDecimal.ZERO : assessment.getTotalScore();
    }

    private BigDecimal latestPerformance(Long employeeId) {
        PerformanceRecord record = performanceMapper.selectOne(Wrappers.<PerformanceRecord>lambdaQuery()
                .eq(PerformanceRecord::getEmployeeId, employeeId)
                .orderByDesc(PerformanceRecord::getPerfYear)
                .orderByDesc(PerformanceRecord::getId)
                .last("LIMIT 1"));
        return record == null || record.getScore() == null ? BigDecimal.valueOf(60) : record.getScore();
    }

    private Map<Long, BigDecimal> latestPotentialMap() {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PotentialAssessment assessment : potentialMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery()
                        .orderByDesc(PotentialAssessment::getAssessYear)
                        .orderByDesc(PotentialAssessment::getId))) {
            result.putIfAbsent(assessment.getEmployeeId(),
                    assessment.getTotalScore() == null ? BigDecimal.ZERO : assessment.getTotalScore());
        }
        return result;
    }

    private Map<Long, BigDecimal> latestPerformanceMap() {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PerformanceRecord record : performanceMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
                        .orderByDesc(PerformanceRecord::getPerfYear)
                        .orderByDesc(PerformanceRecord::getId))) {
            result.putIfAbsent(record.getEmployeeId(),
                    record.getScore() == null ? BigDecimal.valueOf(60) : record.getScore());
        }
        return result;
    }

    // ---------- 通用 ----------

    private List<TalentPoolMember> scopedMembers(CurrentUser user) {
        var wrapper = Wrappers.<TalentPoolMember>lambdaQuery();
        ScopeHelper.apply(wrapper, TalentPoolMember::getDeptId, TalentPoolMember::getEmployeeId, user);
        return memberMapper.selectList(wrapper);
    }

    private List<TalentPoolMember> scopedMemberList(Long poolId, CurrentUser user) {
        var wrapper = Wrappers.<TalentPoolMember>lambdaQuery().eq(TalentPoolMember::getPoolId, poolId);
        ScopeHelper.apply(wrapper, TalentPoolMember::getDeptId, TalentPoolMember::getEmployeeId, user);
        return memberMapper.selectList(wrapper);
    }

    private BigDecimal average(List<TalentPoolMember> members, boolean potential) {
        List<BigDecimal> values = members.stream()
                .filter(m -> m.getStatus() != null && m.getStatus() == 1)
                .map(m -> potential ? m.getPotentialScore() : m.getPerformanceScore())
                .filter(Objects::nonNull)
                .toList();
        if (values.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }

    private void refreshCount(Long poolId) {
        TalentPool pool = poolMapper.selectById(poolId);
        if (pool == null) {
            return;
        }
        Long count = memberMapper.selectCount(Wrappers.<TalentPoolMember>lambdaQuery()
                .eq(TalentPoolMember::getPoolId, poolId)
                .eq(TalentPoolMember::getStatus, 1));
        pool.setMemberCount(count == null ? 0 : count.intValue());
        poolMapper.updateById(pool);
    }

    private TalentPool requirePool(Long id) {
        TalentPool pool = poolMapper.selectById(id);
        if (pool == null) {
            throw new BizException(404, "人才池不存在");
        }
        return pool;
    }

    private Employee visibleEmployee(Long id, CurrentUser user) {
        Employee employee = employeeMapper.selectById(id);
        if (employee == null || (employee.getDeleted() != null && employee.getDeleted() == 1)) {
            throw new BizException(404, "员工不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(user.deptId(), employee.getDeptId())) {
            throw new BizException(403, "无权操作其他部门员工");
        }
        return employee;
    }

    private void checkMemberScope(TalentPoolMember member, CurrentUser user) {
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !Objects.equals(user.deptId(), member.getDeptId())) {
                throw new BizException(403, "无权维护其他部门池成员");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(member.getEmployeeId()))) {
                throw new BizException(403, "无权维护他人池成员");
            }
        }
    }

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }

    private SuccessionS2Dtos.PoolVO toVO(TalentPool p, Long members) {
        return new SuccessionS2Dtos.PoolVO(p.getId(), p.getPoolCode(), p.getPoolName(), p.getPoolType(),
                p.getDescription(), p.getCriteriaDesc(), p.getTargetSize(),
                members == null ? 0 : members.intValue(), p.getOwnerId(), p.getStatus());
    }

    private record Candidate(Employee employee,
                             BigDecimal potential,
                             BigDecimal performance,
                             BigDecimal match,
                             String readiness,
                             String inReason) {
    }
}
