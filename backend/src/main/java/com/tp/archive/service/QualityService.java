package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.dto.QualityDtos;
import com.tp.archive.entity.DataQualityIssue;
import com.tp.archive.entity.DataQualityRule;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeContract;
import com.tp.archive.mapper.DataQualityIssueMapper;
import com.tp.archive.mapper.DataQualityRuleMapper;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeContractMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 数据质量中心：规则 → 扫描 → 异常 → 修复/忽略。 */
@Service
public class QualityService {

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$");
    private static final int MAX_PER_RULE = 60;

    private final DataQualityRuleMapper ruleMapper;
    private final DataQualityIssueMapper issueMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeContractMapper contractMapper;
    private final DepartmentMapper departmentMapper;

    public QualityService(DataQualityRuleMapper ruleMapper,
                          DataQualityIssueMapper issueMapper,
                          EmployeeMapper employeeMapper,
                          EmployeeContractMapper contractMapper,
                          DepartmentMapper departmentMapper) {
        this.ruleMapper = ruleMapper;
        this.issueMapper = issueMapper;
        this.employeeMapper = employeeMapper;
        this.contractMapper = contractMapper;
        this.departmentMapper = departmentMapper;
    }

    public List<DataQualityRule> rules() {
        return ruleMapper.selectList(Wrappers.<DataQualityRule>lambdaQuery().orderByAsc(DataQualityRule::getId));
    }

    @Transactional
    public Long saveRule(DataQualityRule rule) {
        if (!StringUtils.hasText(rule.getRuleCode()) || !StringUtils.hasText(rule.getRuleName())) {
            throw new BizException(400, "规则编码与名称不能为空");
        }
        if (rule.getId() == null) {
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
        }
        return rule.getId();
    }

    public PageResult<QualityDtos.IssueVO> issues(long pageNo, long pageSize, String keyword,
                                                  Integer status, Integer severity, Long ruleId,
                                                  CurrentUser user) {
        var wrapper = Wrappers.<DataQualityIssue>lambdaQuery()
                .eq(status != null, DataQualityIssue::getStatus, status)
                .eq(severity != null, DataQualityIssue::getSeverity, severity)
                .eq(ruleId != null, DataQualityIssue::getRuleId, ruleId)
                .like(StringUtils.hasText(keyword), DataQualityIssue::getIssueDesc, keyword)
                .orderByDesc(DataQualityIssue::getCreateTime);
        ScopeHelper.apply(wrapper, DataQualityIssue::getDeptId, DataQualityIssue::getEmployeeId, user);
        Page<DataQualityIssue> page = issueMapper.selectPage(
                new Page<>(Math.max(pageNo, 1), Math.min(Math.max(pageSize, 1), 100)), wrapper);
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    public QualityDtos.QualitySummary summary(CurrentUser user) {
        var wrapper = Wrappers.<DataQualityIssue>lambdaQuery();
        ScopeHelper.apply(wrapper, DataQualityIssue::getDeptId, DataQualityIssue::getEmployeeId, user);
        List<DataQualityIssue> rows = issueMapper.selectList(wrapper);
        long open = rows.stream().filter(i -> i.getStatus() != null && i.getStatus() == 0).count();
        long fixed = rows.stream().filter(i -> i.getStatus() != null && i.getStatus() == 1).count();
        long ignored = rows.stream().filter(i -> i.getStatus() != null && i.getStatus() == 2).count();
        long severe = rows.stream().filter(i -> i.getSeverity() != null && i.getSeverity() == 3).count();
        long warning = rows.stream().filter(i -> i.getSeverity() != null && i.getSeverity() == 2).count();
        long info = rows.stream().filter(i -> i.getSeverity() != null && i.getSeverity() == 1).count();
        int score = 100 - (int) (severe * 5 + warning * 2 + info * 0.5);
        score = Math.max(0, Math.min(100, score));
        return new QualityDtos.QualitySummary(score, rows.size(), open, fixed, ignored, severe, warning, info);
    }

    @Transactional
    public QualityDtos.ScanResult scan(CurrentUser user) {
        List<DataQualityRule> rules = ruleMapper.selectList(Wrappers.<DataQualityRule>lambdaQuery()
                .eq(DataQualityRule::getEnabled, 1));
        if (rules.isEmpty()) {
            return new QualityDtos.ScanResult("", 0, 0, 0);
        }
        String batch = "DQ" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        var empWrapper = Wrappers.<Employee>lambdaQuery().ne(Employee::getStatus, 3);
        ScopeHelper.apply(empWrapper, Employee::getDeptId, Employee::getId, user);
        List<Employee> employees = employeeMapper.selectList(empWrapper);

        var contractWrapper = Wrappers.<EmployeeContract>lambdaQuery();
        ScopeHelper.apply(contractWrapper, EmployeeContract::getDeptId, EmployeeContract::getEmployeeId, user);
        Set<Long> contractIds = contractMapper.selectList(contractWrapper).stream()
                .map(EmployeeContract::getEmployeeId).collect(Collectors.toCollection(HashSet::new));

        int created = 0;
        int skipped = 0;
        for (DataQualityRule rule : rules) {
            // 每次扫描重建该规则的待修复异常，避免重复堆积
            issueMapper.delete(Wrappers.<DataQualityIssue>lambdaQuery()
                    .eq(DataQualityIssue::getRuleId, rule.getId())
                    .eq(DataQualityIssue::getStatus, 0));
            int count = 0;
            for (Employee e : employees) {
                if (!match(rule, e, contractIds)) {
                    continue;
                }
                if (count >= MAX_PER_RULE) {
                    skipped++;
                    continue;
                }
                DataQualityIssue issue = new DataQualityIssue();
                issue.setRuleId(rule.getId());
                issue.setDeptId(e.getDeptId());
                issue.setEmployeeId(e.getId());
                issue.setTargetTable(rule.getTargetTable());
                issue.setTargetId(e.getId());
                issue.setFieldName(rule.getTargetField());
                issue.setIssueDesc(rule.getRuleName() + "：" + e.getName() + "（" + e.getEmployeeNo() + "）");
                issue.setSeverity(rule.getSeverity());
                issue.setStatus(0);
                issue.setScanBatch(batch);
                issueMapper.insert(issue);
                created++;
                count++;
            }
        }
        return new QualityDtos.ScanResult(batch, rules.size(), created, skipped);
    }

    @Transactional
    public void fix(Long id, CurrentUser user) {
        DataQualityIssue issue = requireVisible(id, user);
        issue.setStatus(1);
        issue.setFixTime(LocalDateTime.now());
        issue.setFixBy(user.id());
        issueMapper.updateById(issue);
    }

    @Transactional
    public void ignore(Long id, CurrentUser user) {
        DataQualityIssue issue = requireVisible(id, user);
        issue.setStatus(2);
        issue.setFixTime(LocalDateTime.now());
        issue.setFixBy(user.id());
        issueMapper.updateById(issue);
    }

    private boolean match(DataQualityRule rule, Employee e, Set<Long> contractIds) {
        String code = rule.getRuleCode() == null ? "" : rule.getRuleCode().toUpperCase();
        if (code.contains("CONTRACT")) {
            return !contractIds.contains(e.getId());
        }
        if (code.contains("EMAIL_FORMAT")) {
            return StringUtils.hasText(e.getEmail()) && !EMAIL.matcher(e.getEmail()).matches();
        }
        if (code.contains("PHONE")) {
            return !StringUtils.hasText(e.getPhone());
        }
        if (code.contains("EMAIL")) {
            return !StringUtils.hasText(e.getEmail());
        }
        if (code.contains("EDUCATION")) {
            return !StringUtils.hasText(e.getEducation());
        }
        if (code.contains("BIRTH")) {
            return e.getBirthDate() == null;
        }
        if (code.contains("POSITION")) {
            return e.getPositionId() == null;
        }
        if (code.contains("HIRE_FUTURE")) {
            return e.getHireDate() != null && e.getHireDate().isAfter(LocalDate.now());
        }
        String field = rule.getTargetField() == null ? "" : rule.getTargetField();
        return switch (field) {
            case "phone" -> !StringUtils.hasText(e.getPhone());
            case "email" -> !StringUtils.hasText(e.getEmail());
            case "education" -> !StringUtils.hasText(e.getEducation());
            case "birth_date" -> e.getBirthDate() == null;
            case "position_id" -> e.getPositionId() == null;
            default -> false;
        };
    }

    private DataQualityIssue requireVisible(Long id, CurrentUser user) {
        DataQualityIssue issue = issueMapper.selectById(id);
        if (issue == null) {
            throw new BizException(404, "质量问题不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(issue.getDeptId())) {
                throw new BizException(403, "无权处理其他部门问题");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(issue.getEmployeeId()))) {
                throw new BizException(403, "无权处理他人问题");
            }
        }
        return issue;
    }

    private List<QualityDtos.IssueVO> toVOs(List<DataQualityIssue> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, DataQualityRule> rules = new HashMap<>();
        ruleMapper.selectBatchIds(rows.stream().map(DataQualityIssue::getRuleId).distinct().toList())
                .forEach(r -> rules.put(r.getId(), r));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, String> employeeNames = employeeMapper.selectBatchIds(
                        rows.stream().map(DataQualityIssue::getEmployeeId)
                                .filter(java.util.Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));

        return rows.stream().map(i -> {
            DataQualityRule rule = rules.get(i.getRuleId());
            return new QualityDtos.IssueVO(
                    i.getId(), i.getRuleId(), rule == null ? "" : rule.getRuleCode(),
                    rule == null ? "" : rule.getRuleName(), i.getDeptId(),
                    deptNames.getOrDefault(i.getDeptId(), ""), i.getEmployeeId(),
                    employeeNames.getOrDefault(i.getEmployeeId(), ""), i.getTargetTable(), i.getTargetId(),
                    i.getFieldName(), i.getIssueDesc(), i.getSeverity(), i.getStatus(),
                    i.getFixTime(), i.getScanBatch(), i.getCreateTime());
        }).toList();
    }
}
