package com.tp.training.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.entity.Certification;
import com.tp.training.entity.CreditRecord;
import com.tp.training.entity.EmployeeCertification;
import com.tp.training.mapper.CertificationMapper;
import com.tp.training.mapper.CreditRecordMapper;
import com.tp.training.mapper.EmployeeCertificationMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 认证与学分：认证项目、员工认证、学分流水与年度账户。 */
@Service
public class TrainingCreditService {

    private final CertificationMapper certificationMapper;
    private final EmployeeCertificationMapper employeeCertMapper;
    private final CreditRecordMapper creditMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;

    public TrainingCreditService(CertificationMapper certificationMapper,
                                 EmployeeCertificationMapper employeeCertMapper,
                                 CreditRecordMapper creditMapper,
                                 EmployeeMapper employeeMapper,
                                 DepartmentMapper departmentMapper) {
        this.certificationMapper = certificationMapper;
        this.employeeCertMapper = employeeCertMapper;
        this.creditMapper = creditMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
    }

    public List<TrainingS2Dtos.CertificationVO> certifications() {
        List<Certification> list = certificationMapper.selectList(Wrappers.<Certification>lambdaQuery()
                .orderByAsc(Certification::getCertType).orderByAsc(Certification::getId));
        Map<Long, Long> holders = employeeCertMapper.selectList(Wrappers.<EmployeeCertification>lambdaQuery())
                .stream().collect(Collectors.groupingBy(EmployeeCertification::getCertificationId,
                        Collectors.counting()));
        return list.stream().map(c -> new TrainingS2Dtos.CertificationVO(
                c.getId(), c.getCertCode(), c.getCertName(), c.getCertType(), c.getIssuer(), c.getLevel(),
                c.getCredit(), c.getValidMonths(), c.getDescription(), c.getStatus(),
                holders.getOrDefault(c.getId(), 0L))).toList();
    }

    @Transactional
    public Long saveCertification(Long id, Certification req) {
        if (!StringUtils.hasText(req.getCertCode()) || !StringUtils.hasText(req.getCertName())) {
            throw new BizException(400, "认证编码与名称不能为空");
        }
        Certification owner = certificationMapper.selectOne(Wrappers.<Certification>lambdaQuery()
                .eq(Certification::getCertCode, req.getCertCode().trim()));
        if (owner != null && !owner.getId().equals(id)) {
            throw new BizException(2003, "认证编码已存在");
        }
        Certification cert = id == null ? new Certification() : requireCertification(id);
        cert.setCertCode(req.getCertCode().trim());
        cert.setCertName(req.getCertName().trim());
        cert.setCertType(StringUtils.hasText(req.getCertType()) ? req.getCertType() : "PRO");
        cert.setIssuer(req.getIssuer());
        cert.setLevel(req.getLevel());
        cert.setCredit(req.getCredit() == null ? BigDecimal.ZERO : req.getCredit());
        cert.setValidMonths(req.getValidMonths() == null ? 36 : req.getValidMonths());
        cert.setDescription(req.getDescription());
        cert.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        if (id == null) {
            certificationMapper.insert(cert);
        } else {
            certificationMapper.updateById(cert);
        }
        return cert.getId();
    }

    public PageResult<TrainingS2Dtos.EmployeeCertVO> employeeCertifications(
            TrainingS2Dtos.EmployeeCertQuery q, CurrentUser user) {
        var wrapper = Wrappers.<EmployeeCertification>lambdaQuery()
                .eq(q.getStatus() != null, EmployeeCertification::getStatus, q.getStatus())
                .eq(q.getDeptId() != null, EmployeeCertification::getDeptId, q.getDeptId())
                .like(StringUtils.hasText(q.getKeyword()), EmployeeCertification::getCertName, q.getKeyword())
                .orderByDesc(EmployeeCertification::getIssueDate)
                .orderByAsc(EmployeeCertification::getId);
        if (StringUtils.hasText(q.getCertType())) {
            List<Long> certIds = certificationMapper.selectList(Wrappers.<Certification>lambdaQuery()
                            .eq(Certification::getCertType, q.getCertType()))
                    .stream().map(Certification::getId).toList();
            if (certIds.isEmpty()) {
                return new PageResult<>(0, q.getPageNo(), q.getPageSize(), List.of());
            }
            wrapper.in(EmployeeCertification::getCertificationId, certIds);
        }
        ScopeHelper.apply(wrapper, EmployeeCertification::getDeptId,
                EmployeeCertification::getEmployeeId, user);
        Page<EmployeeCertification> page = employeeCertMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        Map<Long, Employee> employees = page.getRecords().isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(page.getRecords().stream()
                        .map(EmployeeCertification::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, Certification> certs = certificationMapper.selectList(null).stream()
                .collect(Collectors.toMap(Certification::getId, c -> c, (a, b) -> a));
        Map<Long, String> deptNames = departmentNames();

        List<TrainingS2Dtos.EmployeeCertVO> records = page.getRecords().stream().map(ec -> {
            Employee emp = employees.get(ec.getEmployeeId());
            Certification cert = certs.get(ec.getCertificationId());
            return new TrainingS2Dtos.EmployeeCertVO(
                    ec.getId(), ec.getEmployeeId(), emp == null ? "" : emp.getEmployeeNo(),
                    emp == null ? "已删除员工" : emp.getName(), ec.getDeptId(),
                    deptNames.getOrDefault(ec.getDeptId(), ""), ec.getCertificationId(), ec.getCertName(),
                    cert == null ? "" : cert.getCertType(), ec.getCertNo(), ec.getIssueDate(),
                    ec.getExpireDate(), ec.getStatus(), ec.getCreditEarned(), ec.getRemark());
        }).toList();
        return PageResult.of(page, records);
    }

    @Transactional
    public Long grantCertification(TrainingS2Dtos.GrantCertRequest req, CurrentUser user) {
        Employee employee = visibleEmployee(req.employeeId(), user);
        Certification cert = requireCertification(req.certificationId());
        LocalDate issue = req.issueDate() == null ? LocalDate.now() : req.issueDate();
        LocalDate expire = req.expireDate();
        if (expire == null && cert.getValidMonths() != null && cert.getValidMonths() > 0) {
            expire = issue.plusMonths(cert.getValidMonths());
        }
        String certNo = StringUtils.hasText(req.certNo())
                ? req.certNo().trim()
                : "EC-" + employee.getId() + "-" + cert.getId();
        EmployeeCertification exists = employeeCertMapper.selectOne(
                Wrappers.<EmployeeCertification>lambdaQuery()
                        .eq(EmployeeCertification::getEmployeeId, employee.getId())
                        .eq(EmployeeCertification::getCertNo, certNo)
                        .last("LIMIT 1"));
        if (exists != null) {
            throw new BizException(2003, "该员工已登记此证书编号");
        }
        EmployeeCertification ec = new EmployeeCertification();
        ec.setEmployeeId(employee.getId());
        ec.setDeptId(employee.getDeptId());
        ec.setCertificationId(cert.getId());
        ec.setCertName(cert.getCertName());
        ec.setCertNo(certNo);
        ec.setIssueDate(issue);
        ec.setExpireDate(expire);
        ec.setStatus(expire != null && expire.isBefore(LocalDate.now()) ? 2 : 1);
        ec.setCreditEarned(cert.getCredit() == null ? BigDecimal.ZERO : cert.getCredit());
        ec.setRemark(req.remark());
        employeeCertMapper.insert(ec);

        CreditRecord record = new CreditRecord();
        record.setEmployeeId(employee.getId());
        record.setDeptId(employee.getDeptId());
        record.setSourceType("CERT");
        record.setSourceId(cert.getId());
        record.setCredit(ec.getCreditEarned());
        record.setYear(issue.getYear());
        record.setReason("取得认证：" + cert.getCertName());
        record.setRecordDate(issue);
        creditMapper.insert(record);
        return ec.getId();
    }

    public PageResult<TrainingS2Dtos.CreditRecordVO> credits(TrainingS2Dtos.CreditQuery q,
                                                             CurrentUser user) {
        var wrapper = Wrappers.<CreditRecord>lambdaQuery()
                .eq(q.getEmployeeId() != null, CreditRecord::getEmployeeId, q.getEmployeeId())
                .eq(q.getYear() != null, CreditRecord::getYear, q.getYear())
                .eq(StringUtils.hasText(q.getSourceType()), CreditRecord::getSourceType, q.getSourceType())
                .eq(q.getDeptId() != null, CreditRecord::getDeptId, q.getDeptId())
                .orderByDesc(CreditRecord::getRecordDate)
                .orderByDesc(CreditRecord::getId);
        ScopeHelper.apply(wrapper, CreditRecord::getDeptId, CreditRecord::getEmployeeId, user);
        Page<CreditRecord> page = creditMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        Map<Long, Employee> employees = page.getRecords().isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(page.getRecords().stream()
                        .map(CreditRecord::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = departmentNames();
        return PageResult.of(page, page.getRecords().stream().map(c -> {
            Employee emp = employees.get(c.getEmployeeId());
            return new TrainingS2Dtos.CreditRecordVO(
                    c.getId(), c.getEmployeeId(), emp == null ? "已删除员工" : emp.getName(),
                    c.getDeptId(), deptNames.getOrDefault(c.getDeptId(), ""), c.getSourceType(),
                    c.getSourceId(), c.getCredit(), c.getYear(), c.getReason(), c.getRecordDate());
        }).toList());
    }

    public List<TrainingS2Dtos.CreditSummaryVO> creditSummaries(Integer year, CurrentUser user) {
        int y = year == null ? LocalDate.now().getYear() : year;
        var wrapper = Wrappers.<CreditRecord>lambdaQuery().eq(CreditRecord::getYear, y);
        ScopeHelper.apply(wrapper, CreditRecord::getDeptId, CreditRecord::getEmployeeId, user);
        List<CreditRecord> records = creditMapper.selectList(wrapper);
        Map<Long, List<CreditRecord>> grouped = records.stream()
                .collect(Collectors.groupingBy(CreditRecord::getEmployeeId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, Employee> employees = grouped.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(grouped.keySet()).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = departmentNames();

        return grouped.entrySet().stream().map(entry -> {
            Employee emp = employees.get(entry.getKey());
            BigDecimal course = sumByType(entry.getValue(), "COURSE");
            BigDecimal cert = sumByType(entry.getValue(), "CERT");
            BigDecimal mentor = sumByType(entry.getValue(), "MENTOR");
            BigDecimal total = course.add(cert).add(mentor);
            return new TrainingS2Dtos.CreditSummaryVO(
                    entry.getKey(), emp == null ? "" : emp.getEmployeeNo(),
                    emp == null ? "已删除员工" : emp.getName(),
                    emp == null ? null : emp.getDeptId(),
                    emp == null ? "" : deptNames.getOrDefault(emp.getDeptId(), ""),
                    total, course, cert, mentor, entry.getValue().size());
        }).sorted(Comparator.comparing(TrainingS2Dtos.CreditSummaryVO::totalCredit).reversed()).toList();
    }

    // ---------- 内部 ----------

    private BigDecimal sumByType(List<CreditRecord> records, String type) {
        return records.stream().filter(r -> type.equals(r.getSourceType()))
                .map(r -> r.getCredit() == null ? BigDecimal.ZERO : r.getCredit())
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(1, RoundingMode.HALF_UP);
    }

    private Certification requireCertification(Long id) {
        Certification cert = certificationMapper.selectById(id);
        if (cert == null) {
            throw new BizException(404, "认证项目不存在");
        }
        return cert;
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
