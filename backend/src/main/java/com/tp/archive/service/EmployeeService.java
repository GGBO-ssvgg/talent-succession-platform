package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.dto.AgentEmployeeQuery;
import com.tp.archive.dto.EmployeeQuery;
import com.tp.archive.dto.EmployeeSaveRequest;
import com.tp.archive.dto.EmployeeVO;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class EmployeeService {

    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final PotentialAssessmentMapper potentialAssessmentMapper;
    private final EmployeeSkillMapper employeeSkillMapper;

    public EmployeeService(EmployeeMapper employeeMapper,
                           DepartmentMapper departmentMapper,
                           PositionMapper positionMapper,
                           PerformanceRecordMapper performanceRecordMapper,
                           PotentialAssessmentMapper potentialAssessmentMapper,
                           EmployeeSkillMapper employeeSkillMapper) {
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
        this.performanceRecordMapper = performanceRecordMapper;
        this.potentialAssessmentMapper = potentialAssessmentMapper;
        this.employeeSkillMapper = employeeSkillMapper;
    }

    public PageResult<EmployeeVO> page(EmployeeQuery q, CurrentUser user) {
        long pageNo = Math.max(q.getPageNo(), 1);
        long pageSize = Math.min(Math.max(q.getPageSize(), 1), 200);
        Page<Employee> page = employeeMapper.selectPage(new Page<>(pageNo, pageSize), buildWrapper(q, user));
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    /** 导出用：不分页，仍受数据范围约束。 */
    public List<EmployeeVO> listForExport(EmployeeQuery q, CurrentUser user) {
        Page<Employee> page = employeeMapper.selectPage(new Page<>(1, 5000), buildWrapper(q, user));
        return toVOs(page.getRecords());
    }

    /**
     * Agent 工具专用：受控筛选 + 分组统计。
     * 只返回 total、聚合计数与最多 10 条精简明细，避免把人名列表灌进模型上下文。
     */
    public Map<String, Object> agentSummary(AgentEmployeeQuery q, CurrentUser user) {
        EmployeeQuery base = new EmployeeQuery();
        base.setKeyword(q.getKeyword());
        base.setDeptId(q.getDeptId());
        base.setPositionId(q.getPositionId());
        base.setStatus(q.getStatus());
        base.setWorkYearsMin(q.getTenureMin());
        base.setWorkYearsMax(q.getTenureMax());
        var wrapper = buildWrapper(base, user);
        applyEmployeeFilters(wrapper, q);

        List<Employee> rows = new ArrayList<>(employeeMapper.selectList(wrapper));
        if (rows.isEmpty()) {
            return summary(0, q, List.of(), List.of());
        }

        List<Long> ids = rows.stream().map(Employee::getId).toList();
        Map<Long, PerformanceRecord> perfMap = performanceMap(ids, q.getPerfYear());
        Map<Long, PotentialAssessment> potentialMap = potentialMap(ids);
        Map<Long, List<EmployeeSkill>> skillMap = skillMap(ids);

        rows = rows.stream()
                .filter(e -> matchesPerf(q, perfMap.get(e.getId()))
                        && matchesPotential(q, potentialMap.get(e.getId()))
                        && matchesSkill(q, skillMap.getOrDefault(e.getId(), List.of())))
                .collect(Collectors.toCollection(ArrayList::new));

        rows.sort(comparator(q, perfMap, potentialMap));

        int pageSize = q.isView()
                ? Math.min(Math.max(q.getPageSize(), 1), 50)
                : Math.min(Math.max(q.getLimit(), 1), 10);
        int page = q.isView() ? Math.max(q.getPage(), 1) : 1;
        int from = Math.min((page - 1) * pageSize, rows.size());
        int to = Math.min(from + pageSize, rows.size());
        List<Employee> selected = rows.subList(from, to);
        List<EmployeeVO> vos = toVOs(selected);
        List<Map<String, Object>> records = vos.stream()
                .map(v -> slim(v, perfMap.get(v.id()), potentialMap.get(v.id()),
                        skillMap.getOrDefault(v.id(), List.of()).size()))
                .toList();

        return summary(rows.size(), q, records, aggregate(rows, trimmed(q.getGroupBy())));
    }

    private Map<String, Object> summary(long total, AgentEmployeeQuery q,
                                        List<Map<String, Object>> records,
                                        List<Map<String, Object>> aggregates) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("groupBy", trimmed(q.getGroupBy()));
        data.put("aggregates", aggregates);
        data.put("records", records);
        data.put("recordsHint", "明细最多 10 条；统计问答请用 total 与 aggregates，不要逐条复述 records");
        if (q.isView()) {
            data.put("view", viewDescriptor(q, total));
            data.put("recordsHint", "已生成界面卡片，明细由前端直接加载；回答只需引用 total 与 aggregates");
        }
        return data;
    }

    /** 展示型调用的卡片描述符：仅白名单类型 + 筛选参数，前端按同一条件分页取数。 */
    private Map<String, Object> viewDescriptor(AgentEmployeeQuery q, long total) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("keyword", trimmed(q.getKeyword()));
        params.put("deptId", q.getDeptId());
        params.put("positionId", q.getPositionId());
        params.put("positionLevel", trimmed(q.getPositionLevel()));
        params.put("status", q.getStatus());
        params.put("gender", q.getGender());
        params.put("education", trimmed(q.getEducation()));
        params.put("tenureMin", q.getTenureMin());
        params.put("tenureMax", q.getTenureMax());
        params.put("ageMin", q.getAgeMin());
        params.put("ageMax", q.getAgeMax());
        params.put("hireDateMin", q.getHireDateMin() == null ? null : q.getHireDateMin().toString());
        params.put("hireDateMax", q.getHireDateMax() == null ? null : q.getHireDateMax().toString());
        params.put("perfYear", q.getPerfYear());
        params.put("perfMinScore", q.getPerfMinScore());
        params.put("perfRating", trimmed(q.getPerfRating()));
        params.put("potentialMinScore", q.getPotentialMinScore());
        params.put("potentialLevel", trimmed(q.getPotentialLevel()));
        params.put("skillId", q.getSkillId());
        params.put("skillMinLevel", q.getSkillMinLevel());
        params.put("certifiedOnly", q.getCertifiedOnly());
        params.put("sortBy", trimmed(q.getSortBy()));
        params.put("sortOrder", trimmed(q.getSortOrder()));
        params.put("groupBy", trimmed(q.getGroupBy()));
        params.values().removeIf(Objects::isNull);

        Map<String, Object> view = new LinkedHashMap<>();
        view.put("type", "employee_table");
        view.put("title", "员工明细");
        view.put("total", total);
        view.put("pageSize", 20);
        view.put("params", params);
        return view;
    }

    private String trimmed(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /** 员工表自身字段的筛选：职级、性别、学历、年龄、入职日期。 */
    private void applyEmployeeFilters(
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Employee> wrapper,
            AgentEmployeeQuery q) {
        if (StringUtils.hasText(q.getPositionLevel())) {
            List<Long> positionIds = positionMapper.selectList(Wrappers.<Position>lambdaQuery()
                            .eq(Position::getPositionLevel, q.getPositionLevel().trim()))
                    .stream().map(Position::getId).toList();
            if (positionIds.isEmpty()) {
                wrapper.eq(Employee::getId, -1L);
            } else {
                wrapper.in(Employee::getPositionId, positionIds);
            }
        }
        wrapper.eq(q.getGender() != null, Employee::getGender, q.getGender())
                .eq(StringUtils.hasText(q.getEducation()), Employee::getEducation, trimmed(q.getEducation()))
                .ge(q.getHireDateMin() != null, Employee::getHireDate, q.getHireDateMin())
                .le(q.getHireDateMax() != null, Employee::getHireDate, q.getHireDateMax());

        LocalDate today = LocalDate.now();
        if (q.getAgeMin() != null) {
            wrapper.le(Employee::getBirthDate, today.minusYears(q.getAgeMin()));
        }
        if (q.getAgeMax() != null) {
            wrapper.gt(Employee::getBirthDate, today.minusYears(q.getAgeMax() + 1L));
        }
    }

    /** 每名员工取最近一次绩效；指定年度时只取该年度。 */
    private Map<Long, PerformanceRecord> performanceMap(List<Long> employeeIds, Integer year) {
        Map<Long, PerformanceRecord> map = new HashMap<>();
        if (employeeIds.isEmpty()) {
            return map;
        }
        List<PerformanceRecord> list = performanceRecordMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
                        .in(PerformanceRecord::getEmployeeId, employeeIds)
                        .eq(year != null, PerformanceRecord::getPerfYear, year));
        for (PerformanceRecord row : list) {
            PerformanceRecord old = map.get(row.getEmployeeId());
            if (old == null || row.getPerfYear() > old.getPerfYear()) {
                map.put(row.getEmployeeId(), row);
            }
        }
        return map;
    }

    /** 每名员工取最近一次潜力评估。 */
    private Map<Long, PotentialAssessment> potentialMap(List<Long> employeeIds) {
        Map<Long, PotentialAssessment> map = new HashMap<>();
        if (employeeIds.isEmpty()) {
            return map;
        }
        List<PotentialAssessment> list = potentialAssessmentMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery()
                        .in(PotentialAssessment::getEmployeeId, employeeIds));
        for (PotentialAssessment row : list) {
            PotentialAssessment old = map.get(row.getEmployeeId());
            if (old == null || row.getAssessYear() > old.getAssessYear()) {
                map.put(row.getEmployeeId(), row);
            }
        }
        return map;
    }

    private Map<Long, List<EmployeeSkill>> skillMap(List<Long> employeeIds) {
        if (employeeIds.isEmpty()) {
            return Map.of();
        }
        return employeeSkillMapper.selectList(Wrappers.<EmployeeSkill>lambdaQuery()
                        .in(EmployeeSkill::getEmployeeId, employeeIds))
                .stream().collect(Collectors.groupingBy(EmployeeSkill::getEmployeeId));
    }

    private boolean matchesPerf(AgentEmployeeQuery q, PerformanceRecord record) {
        boolean active = q.getPerfYear() != null || q.getPerfMinScore() != null
                || StringUtils.hasText(q.getPerfRating());
        if (!active) {
            return true;
        }
        if (record == null) {
            return false;
        }
        if (q.getPerfMinScore() != null && record.getScore() != null
                && record.getScore().doubleValue() < q.getPerfMinScore()) {
            return false;
        }
        return !StringUtils.hasText(q.getPerfRating())
                || q.getPerfRating().trim().equalsIgnoreCase(record.getRating());
    }

    private boolean matchesPotential(AgentEmployeeQuery q, PotentialAssessment record) {
        boolean active = q.getPotentialMinScore() != null || StringUtils.hasText(q.getPotentialLevel());
        if (!active) {
            return true;
        }
        if (record == null) {
            return false;
        }
        if (q.getPotentialMinScore() != null && record.getTotalScore() != null
                && record.getTotalScore().doubleValue() < q.getPotentialMinScore()) {
            return false;
        }
        return !StringUtils.hasText(q.getPotentialLevel())
                || q.getPotentialLevel().trim().equalsIgnoreCase(record.getLevel());
    }

    private boolean matchesSkill(AgentEmployeeQuery q, List<EmployeeSkill> skills) {
        boolean active = q.getSkillId() != null || q.getSkillMinLevel() != null
                || Boolean.TRUE.equals(q.getCertifiedOnly());
        if (!active) {
            return true;
        }
        int minLevel = q.getSkillMinLevel() == null ? 1 : q.getSkillMinLevel();
        boolean needCert = Boolean.TRUE.equals(q.getCertifiedOnly());
        return skills.stream().anyMatch(s -> (q.getSkillId() == null || q.getSkillId().equals(s.getSkillId()))
                && s.getSkillLevel() != null && s.getSkillLevel() >= minLevel
                && (!needCert || (s.getCertFlag() != null && s.getCertFlag() == 1)));
    }

    private Comparator<Employee> comparator(AgentEmployeeQuery q,
                                            Map<Long, PerformanceRecord> perfMap,
                                            Map<Long, PotentialAssessment> potentialMap) {
        String sortBy = StringUtils.hasText(q.getSortBy()) ? q.getSortBy().trim().toLowerCase() : "id";
        Comparator<Employee> comparator = switch (sortBy) {
            case "work_years" -> Comparator.comparing(
                    (Employee e) -> e.getWorkYears(), Comparator.nullsFirst(BigDecimal::compareTo));
            case "age" -> Comparator.comparing(
                    (Employee e) -> ageOf(e.getBirthDate()), Comparator.nullsFirst(Integer::compareTo));
            case "perf" -> Comparator.comparing(
                    (Employee e) -> {
                        PerformanceRecord p = perfMap.get(e.getId());
                        return p == null ? null : p.getScore();
                    }, Comparator.nullsFirst(BigDecimal::compareTo));
            case "potential" -> Comparator.comparing(
                    (Employee e) -> {
                        PotentialAssessment p = potentialMap.get(e.getId());
                        return p == null ? null : p.getTotalScore();
                    }, Comparator.nullsFirst(BigDecimal::compareTo));
            default -> Comparator.comparing(Employee::getId);
        };
        boolean asc = "asc".equalsIgnoreCase(trimmed(q.getSortOrder()));
        return asc ? comparator : comparator.reversed();
    }

    private List<Map<String, Object>> aggregate(List<Employee> rows, String groupBy) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows.isEmpty() || groupBy == null) {
            return result;
        }
        if ("dept".equals(groupBy)) {
            Map<Long, Long> counts = rows.stream()
                    .collect(Collectors.groupingBy(Employee::getDeptId, Collectors.counting()));
            Map<Long, String> names = nameMap(
                    departmentMapper.selectBatchIds(counts.keySet()), Department::getId, Department::getDeptName);
            counts.entrySet().stream()
                    .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                    .forEach(e -> result.add(groupItem(names.getOrDefault(e.getKey(), "未分配"), e.getValue())));
            return result;
        }
        if ("tenure".equals(groupBy)) {
            Map<String, Long> counts = rows.stream()
                    .collect(Collectors.groupingBy(e -> tenureBucket(e.getWorkYears()), Collectors.counting()));
            TENURE_BUCKETS.forEach(label -> {
                if (counts.containsKey(label)) {
                    result.add(groupItem(label, counts.get(label)));
                }
            });
            return result;
        }
        if ("status".equals(groupBy)) {
            Map<Integer, Long> counts = rows.stream()
                    .collect(Collectors.groupingBy(e -> e.getStatus() == null ? 0 : e.getStatus(), Collectors.counting()));
            counts.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(e -> result.add(groupItem(statusLabel(e.getKey()), e.getValue())));
            return result;
        }
        if ("education".equals(groupBy)) {
            Map<String, Long> counts = rows.stream()
                    .collect(Collectors.groupingBy(
                            e -> StringUtils.hasText(e.getEducation()) ? e.getEducation().trim() : "未填写",
                            Collectors.counting()));
            counts.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .forEach(e -> result.add(groupItem(e.getKey(), e.getValue())));
            return result;
        }
        if ("age".equals(groupBy)) {
            Map<String, Long> counts = rows.stream()
                    .collect(Collectors.groupingBy(e -> ageBucket(e.getBirthDate()), Collectors.counting()));
            AGE_BUCKETS.forEach(label -> {
                if (counts.containsKey(label)) {
                    result.add(groupItem(label, counts.get(label)));
                }
            });
            return result;
        }
        throw new BizException(400, "不支持的分组维度：" + groupBy);
    }

    private static final List<String> TENURE_BUCKETS =
            List.of("0-3年", "3-5年", "5-8年", "8-10年", "10年以上");

    private static final List<String> AGE_BUCKETS =
            List.of("25岁及以下", "26-30岁", "31-35岁", "36-40岁", "41岁及以上");

    private String tenureBucket(BigDecimal years) {
        double y = years == null ? 0 : years.doubleValue();
        if (y < 3) return "0-3年";
        if (y < 5) return "3-5年";
        if (y < 8) return "5-8年";
        if (y < 10) return "8-10年";
        return "10年以上";
    }

    private String ageBucket(LocalDate birthDate) {
        Integer age = ageOf(birthDate);
        if (age == null || age <= 25) return "25岁及以下";
        if (age <= 30) return "26-30岁";
        if (age <= 35) return "31-35岁";
        if (age <= 40) return "36-40岁";
        return "41岁及以上";
    }

    private String statusLabel(int status) {
        return switch (status) {
            case 1 -> "在职";
            case 2 -> "试用";
            case 3 -> "离职";
            default -> "未知";
        };
    }

    private Map<String, Object> groupItem(String key, long count) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("key", key);
        item.put("count", count);
        return item;
    }

    private Map<String, Object> slim(EmployeeVO v, PerformanceRecord perf,
                                     PotentialAssessment potential, int skillCount) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", v.id());
        item.put("name", v.name());
        item.put("employeeNo", v.employeeNo());
        item.put("deptName", v.deptName());
        item.put("positionName", v.positionName());
        item.put("education", v.education());
        item.put("workYears", v.workYears());
        item.put("birthDate", v.birthDate());
        item.put("age", ageOf(v.birthDate()));
        item.put("hireDate", v.hireDate());
        item.put("status", v.status());
        item.put("latestPerf", perf == null ? null : perfItem(perf));
        item.put("potential", potential == null ? null : potentialItem(potential));
        item.put("skillCount", skillCount);
        return item;
    }

    private Map<String, Object> perfItem(PerformanceRecord perf) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("year", perf.getPerfYear());
        item.put("score", perf.getScore());
        item.put("rating", perf.getRating() == null ? "" : perf.getRating());
        return item;
    }

    private Map<String, Object> potentialItem(PotentialAssessment potential) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("year", potential.getAssessYear());
        item.put("score", potential.getTotalScore());
        item.put("level", potential.getLevel() == null ? "" : potential.getLevel());
        return item;
    }

    private Integer ageOf(LocalDate birthDate) {
        return birthDate == null ? null : Period.between(birthDate, LocalDate.now()).getYears();
    }

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Employee> buildWrapper(
            EmployeeQuery q, CurrentUser user) {
        var wrapper = Wrappers.<Employee>lambdaQuery();
        if (StringUtils.hasText(q.getKeyword())) {
            String kw = q.getKeyword().trim();
            wrapper.and(w -> w.like(Employee::getName, kw).or().like(Employee::getEmployeeNo, kw));
        }
        wrapper.eq(q.getDeptId() != null, Employee::getDeptId, q.getDeptId())
                .eq(q.getPositionId() != null, Employee::getPositionId, q.getPositionId())
                .eq(q.getStatus() != null, Employee::getStatus, q.getStatus())
                .ge(q.getWorkYearsMin() != null, Employee::getWorkYears, q.getWorkYearsMin())
                .le(q.getWorkYearsMax() != null, Employee::getWorkYears, q.getWorkYearsMax())
                .orderByDesc(Employee::getId);

        ScopeHelper.apply(wrapper, Employee::getDeptId, Employee::getId, user);
        return wrapper;
    }

    public EmployeeVO get(Long id, CurrentUser user) {
        Employee employee = requireVisible(id, user);
        return toVOs(List.of(employee)).get(0);
    }

    public Long create(EmployeeSaveRequest req, CurrentUser user) {
        assertUniqueNo(req.employeeNo(), null);
        Employee employee = new Employee();
        copy(req, employee);
        employeeMapper.insert(employee);
        return employee.getId();
    }

    public void update(Long id, EmployeeSaveRequest req, CurrentUser user) {
        requireVisible(id, user);
        assertUniqueNo(req.employeeNo(), id);
        Employee employee = new Employee();
        employee.setId(id);
        copy(req, employee);
        employeeMapper.updateById(employee);
    }

    public void delete(Long id, CurrentUser user) {
        requireVisible(id, user);
        employeeMapper.deleteById(id);
    }

    /** 详情/修改/删除统一走这里，防止改 ID 越权。 */
    private Employee requireVisible(Long id, CurrentUser user) {
        Employee employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw new BizException(2001, "员工不存在");
        }
        Integer scope = user.dataScope();
        boolean allowed = scope == null || scope == 1
                || (scope == 2 && Objects.equals(employee.getDeptId(), user.deptId()))
                || (scope == 3 && Objects.equals(employee.getId(), user.employeeId()));
        if (!allowed) {
            throw new BizException(1403, "无权限访问该员工数据");
        }
        return employee;
    }

    private void assertUniqueNo(String employeeNo, Long excludeId) {
        // 含已逻辑删除记录：唯一索引不区分 deleted
        if (employeeMapper.countByNoIncludingDeleted(employeeNo, excludeId) > 0) {
            throw new BizException(2002, "工号已存在（含已删除记录）：" + employeeNo);
        }
    }

    private void copy(EmployeeSaveRequest req, Employee employee) {
        employee.setEmployeeNo(req.employeeNo().trim());
        employee.setName(req.name().trim());
        employee.setGender(req.gender() == null ? 0 : req.gender());
        employee.setBirthDate(req.birthDate());
        employee.setDeptId(req.deptId());
        employee.setPositionId(req.positionId());
        employee.setHireDate(req.hireDate());
        employee.setEducation(req.education());
        employee.setWorkYears(req.workYears());
        employee.setPhone(req.phone());
        employee.setEmail(req.email());
        employee.setStatus(req.status() == null ? 1 : req.status());
        employee.setRemark(req.remark());
    }

    private List<EmployeeVO> toVOs(List<Employee> employees) {
        if (employees.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, String> deptNames = nameMap(
                departmentMapper.selectBatchIds(employees.stream().map(Employee::getDeptId).distinct().toList()),
                Department::getId, Department::getDeptName);
        Map<Long, String> positionNames = nameMap(
                positionMapper.selectBatchIds(employees.stream().map(Employee::getPositionId).distinct().toList()),
                Position::getId, Position::getPositionName);

        return employees.stream().map(e -> new EmployeeVO(
                e.getId(), e.getEmployeeNo(), e.getName(), e.getGender(),
                e.getDeptId(), deptNames.getOrDefault(e.getDeptId(), ""),
                e.getPositionId(), positionNames.getOrDefault(e.getPositionId(), ""),
                e.getHireDate(), e.getBirthDate(), e.getEducation(), e.getWorkYears(),
                e.getPhone(), e.getEmail(), e.getStatus(), e.getRemark(),
                completeness(e)
        )).toList();
    }

    /** 基础档案完整度：9 个关键字段已填占比，合同/绩效在员工 360 中另行计算。 */
    private int completeness(Employee e) {
        int filled = 0;
        if (StringUtils.hasText(e.getEmployeeNo())) filled++;
        if (StringUtils.hasText(e.getName())) filled++;
        if (e.getDeptId() != null) filled++;
        if (e.getPositionId() != null) filled++;
        if (e.getHireDate() != null) filled++;
        if (StringUtils.hasText(e.getEducation())) filled++;
        if (e.getBirthDate() != null) filled++;
        if (StringUtils.hasText(e.getPhone())) filled++;
        if (StringUtils.hasText(e.getEmail())) filled++;
        return (int) Math.round(filled * 100.0 / 9);
    }

    private <T> Map<Long, String> nameMap(List<T> rows, Function<T, Long> idFn, Function<T, String> nameFn) {
        return rows.stream().collect(Collectors.toMap(idFn, nameFn, (a, b) -> a));
    }
}
