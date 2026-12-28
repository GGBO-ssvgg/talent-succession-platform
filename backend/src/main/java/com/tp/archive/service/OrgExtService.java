package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.dto.OrgExtDtos;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.DepartmentHeadcount;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.JobFamily;
import com.tp.archive.entity.JobGrade;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentHeadcountMapper;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.JobFamilyMapper;
import com.tp.archive.mapper.JobGradeMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 组织架构、编制、职位族职级（S1）。 */
@Service
public class OrgExtService {

    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final DepartmentHeadcountMapper headcountMapper;
    private final JobFamilyMapper jobFamilyMapper;
    private final JobGradeMapper jobGradeMapper;

    public OrgExtService(DepartmentMapper departmentMapper,
                         EmployeeMapper employeeMapper,
                         PositionMapper positionMapper,
                         DepartmentHeadcountMapper headcountMapper,
                         JobFamilyMapper jobFamilyMapper,
                         JobGradeMapper jobGradeMapper) {
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.headcountMapper = headcountMapper;
        this.jobFamilyMapper = jobFamilyMapper;
        this.jobGradeMapper = jobGradeMapper;
    }

    public List<OrgExtDtos.OrgNode> tree(CurrentUser user) {
        int year = LocalDate.now().getYear();
        List<Department> depts = visibleDepartments(user);
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .ne(Employee::getStatus, 3));
        List<Position> positions = positionMapper.selectList(
                Wrappers.<Position>lambdaQuery().eq(Position::getStatus, 1));
        List<DepartmentHeadcount> rows = headcountMapper.selectList(
                Wrappers.<DepartmentHeadcount>lambdaQuery().eq(DepartmentHeadcount::getYear, year));

        Map<Long, Long> onboard = employees.stream()
                .collect(Collectors.groupingBy(Employee::getDeptId, Collectors.counting()));
        Map<Long, Integer> configured = rows.stream()
                .collect(Collectors.toMap(DepartmentHeadcount::getDeptId,
                        r -> r.getHeadcount() == null ? 0 : r.getHeadcount(), (a, b) -> a));
        Map<Long, Integer> positionHead = positions.stream()
                .collect(Collectors.groupingBy(Position::getDeptId,
                        Collectors.summingInt(p -> p.getHeadcount() == null ? 0 : p.getHeadcount())));
        Map<Long, Long> keyCountMap = positions.stream()
                .filter(p -> p.getIsKey() != null && p.getIsKey() == 1)
                .collect(Collectors.groupingBy(Position::getDeptId, Collectors.counting()));
        Map<Long, String> empNames = employees.stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));

        Map<Long, Node> nodes = new HashMap<>();
        for (Department d : depts) {
            int headcount = configured.getOrDefault(d.getId(), positionHead.getOrDefault(d.getId(), 0));
            int onboardCount = onboard.getOrDefault(d.getId(), 0L).intValue();
            long keyCount = keyCountMap.getOrDefault(d.getId(), 0L);
            nodes.put(d.getId(), new Node(d, headcount, onboardCount, keyCount,
                    empNames.getOrDefault(d.getLeaderId(), "")));
        }
        // 组装树：父节点不可见时提升为根，避免数据权限下整棵树消失
        List<Node> roots = new ArrayList<>();
        for (Department d : depts) {
            Node node = nodes.get(d.getId());
            Node parent = nodes.get(d.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children.add(node);
            }
        }
        roots.sort(Comparator.comparing(n -> n.dept.getSortNo() == null ? 0 : n.dept.getSortNo()));
        return roots.stream().map(Node::toRecord).toList();
    }

    public List<OrgExtDtos.HeadcountRow> headcountRows(Integer year, CurrentUser user) {
        int y = year == null ? LocalDate.now().getYear() : year;
        List<Department> depts = visibleDepartments(user);
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .ne(Employee::getStatus, 3));
        Map<Long, Long> onboard = employees.stream()
                .collect(Collectors.groupingBy(Employee::getDeptId, Collectors.counting()));
        Map<Long, DepartmentHeadcount> rows = headcountMapper.selectList(
                        Wrappers.<DepartmentHeadcount>lambdaQuery().eq(DepartmentHeadcount::getYear, y))
                .stream().collect(Collectors.toMap(DepartmentHeadcount::getDeptId, r -> r, (a, b) -> a));
        Map<Long, Integer> positionHead = positionMapper.selectList(
                        Wrappers.<Position>lambdaQuery().eq(Position::getStatus, 1))
                .stream().collect(Collectors.groupingBy(Position::getDeptId,
                        Collectors.summingInt(p -> p.getHeadcount() == null ? 0 : p.getHeadcount())));
        Map<Long, String> deptNames = depts.stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));

        return depts.stream().map(d -> {
            DepartmentHeadcount row = rows.get(d.getId());
            int headcount = row == null
                    ? positionHead.getOrDefault(d.getId(), 0)
                    : (row.getHeadcount() == null ? 0 : row.getHeadcount());
            int on = onboard.getOrDefault(d.getId(), 0L).intValue();
            int gap = Math.max(0, headcount - on);
            return new OrgExtDtos.HeadcountRow(
                    row == null ? null : row.getId(), d.getId(), deptNames.get(d.getId()), y,
                    headcount, on, gap, rate(on, headcount), row == null ? null : row.getRemark());
        }).toList();
    }

    @Transactional
    public List<OrgExtDtos.HeadcountRow> scan(Integer year, CurrentUser user) {
        int y = year == null ? LocalDate.now().getYear() : year;
        List<OrgExtDtos.HeadcountRow> rows = headcountRows(y, user);
        for (OrgExtDtos.HeadcountRow r : rows) {
            DepartmentHeadcount entity = headcountMapper.selectOne(Wrappers.<DepartmentHeadcount>lambdaQuery()
                    .eq(DepartmentHeadcount::getDeptId, r.deptId())
                    .eq(DepartmentHeadcount::getYear, y));
            if (entity == null) {
                entity = new DepartmentHeadcount();
                entity.setDeptId(r.deptId());
                entity.setYear(y);
                entity.setHeadcount(r.headcount());
                entity.setOnboardCount(r.onboardCount());
                entity.setGapNum(r.gapNum());
                entity.setRemark("系统扫描生成");
                headcountMapper.insert(entity);
            } else {
                entity.setOnboardCount(r.onboardCount());
                entity.setGapNum(r.gapNum());
                headcountMapper.updateById(entity);
            }
        }
        return headcountRows(y, user);
    }

    @Transactional
    public void updateHeadcount(Long deptId, Integer year, OrgExtDtos.HeadcountUpdate req, CurrentUser user) {
        if (user.dataScope() != null && user.dataScope() != 1 && !deptId.equals(user.deptId())) {
            throw new BizException(403, "只能维护本部门编制");
        }
        int y = year == null ? LocalDate.now().getYear() : year;
        DepartmentHeadcount entity = headcountMapper.selectOne(Wrappers.<DepartmentHeadcount>lambdaQuery()
                .eq(DepartmentHeadcount::getDeptId, deptId)
                .eq(DepartmentHeadcount::getYear, y));
        if (entity == null) {
            entity = new DepartmentHeadcount();
            entity.setDeptId(deptId);
            entity.setYear(y);
            entity.setHeadcount(req.headcount());
            entity.setOnboardCount(0);
            entity.setGapNum(0);
            entity.setRemark(req.remark());
            headcountMapper.insert(entity);
        } else {
            entity.setHeadcount(req.headcount());
            entity.setRemark(req.remark());
            headcountMapper.updateById(entity);
        }
    }

    public List<JobFamily> jobFamilies() {
        return jobFamilyMapper.selectList(
                Wrappers.<JobFamily>lambdaQuery().orderByAsc(JobFamily::getSortNo));
    }

    public List<OrgExtDtos.GradeRow> grades() {
        Map<Long, String> familyNames = jobFamilyMapper.selectList(null).stream()
                .collect(Collectors.toMap(JobFamily::getId, JobFamily::getFamilyName, (a, b) -> a));
        return jobGradeMapper.selectList(Wrappers.<JobGrade>lambdaQuery()
                        .orderByAsc(JobGrade::getSeries).orderByAsc(JobGrade::getLevelNo))
                .stream().map(g -> new OrgExtDtos.GradeRow(
                        g.getId(), g.getGradeCode(), g.getGradeName(), g.getSeries(), g.getLevelNo(),
                        g.getJobFamilyId(), familyNames.getOrDefault(g.getJobFamilyId(), ""),
                        g.getMinSalary(), g.getMaxSalary()))
                .toList();
    }

    // ---------------- S2：岗位列表与职位族/职级维护 ----------------

    public List<ArchiveS2Dtos.PositionRow> positions(ArchiveS2Dtos.PositionQuery q, CurrentUser user) {
        var wrapper = Wrappers.<Position>lambdaQuery()
                .eq(Position::getStatus, 1)
                .eq(q.getDeptId() != null, Position::getDeptId, q.getDeptId())
                .eq(q.getIsKey() != null, Position::getIsKey, q.getIsKey())
                .and(q.getKeyword() != null && !q.getKeyword().isBlank(), w -> w
                        .like(Position::getPositionName, q.getKeyword())
                        .or().like(Position::getPositionCode, q.getKeyword()))
                .orderByAsc(Position::getDeptId)
                .orderByAsc(Position::getId);
        // 岗位为组织参考数据：本部门范围按 dept_id 过滤
        ScopeHelper.apply(wrapper, Position::getDeptId, Position::getDeptId, user);

        List<Position> positions = positionMapper.selectList(wrapper);
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, Long> onboards = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                        .ne(Employee::getStatus, 3))
                .stream().filter(e -> e.getPositionId() != null)
                .collect(Collectors.groupingBy(Employee::getPositionId, Collectors.counting()));

        return positions.stream().map(p -> {
            long on = onboards.getOrDefault(p.getId(), 0L);
            int head = p.getHeadcount() == null ? 0 : p.getHeadcount();
            return new ArchiveS2Dtos.PositionRow(
                    p.getId(), p.getPositionCode(), p.getPositionName(), p.getDeptId(),
                    deptNames.getOrDefault(p.getDeptId(), ""), p.getPositionLevel(), p.getIsKey(),
                    head, on, Math.max(0, head - (int) on), p.getDescription(), p.getStatus());
        }).toList();
    }

    @Transactional
    public Long saveFamily(Long id, ArchiveS2Dtos.JobFamilyRequest req) {
        JobFamily codeOwner = jobFamilyMapper.selectOne(Wrappers.<JobFamily>lambdaQuery()
                .eq(JobFamily::getFamilyCode, req.familyCode().trim()));
        if (codeOwner != null && !codeOwner.getId().equals(id)) {
            throw new BizException(2003, "职位族编码已存在");
        }
        JobFamily entity = id == null ? new JobFamily() : requireFamily(id);
        entity.setFamilyCode(req.familyCode().trim());
        entity.setFamilyName(req.familyName().trim());
        entity.setDescription(req.description());
        entity.setSortNo(req.sortNo() == null ? 0 : req.sortNo());
        entity.setStatus(req.status() == null ? 1 : req.status());
        if (id == null) {
            jobFamilyMapper.insert(entity);
        } else {
            jobFamilyMapper.updateById(entity);
        }
        return entity.getId();
    }

    @Transactional
    public void deleteFamily(Long id) {
        requireFamily(id);
        Long grades = jobGradeMapper.selectCount(Wrappers.<JobGrade>lambdaQuery()
                .eq(JobGrade::getJobFamilyId, id));
        if (grades != null && grades > 0) {
            throw new BizException(2003, "该职位族下仍有职级，请先移除职级");
        }
        jobFamilyMapper.deleteById(id);
    }

    @Transactional
    public Long saveGrade(Long id, ArchiveS2Dtos.JobGradeRequest req) {
        if (!StringUtils.hasText(req.gradeCode()) || !StringUtils.hasText(req.gradeName())) {
            throw new BizException(400, "职级编码与名称不能为空");
        }
        JobGrade codeOwner = jobGradeMapper.selectOne(Wrappers.<JobGrade>lambdaQuery()
                .eq(JobGrade::getGradeCode, req.gradeCode().trim()));
        if (codeOwner != null && !codeOwner.getId().equals(id)) {
            throw new BizException(2003, "职级编码已存在");
        }
        if (req.jobFamilyId() != null) {
            requireFamily(req.jobFamilyId());
        }
        JobGrade entity = id == null ? new JobGrade() : requireGrade(id);
        entity.setGradeCode(req.gradeCode().trim());
        entity.setGradeName(req.gradeName().trim());
        entity.setJobFamilyId(req.jobFamilyId());
        entity.setSeries(req.series().trim());
        entity.setLevelNo(req.levelNo() == null ? 0 : req.levelNo());
        entity.setMinSalary(req.minSalary() == null ? BigDecimal.ZERO : req.minSalary());
        entity.setMaxSalary(req.maxSalary() == null ? BigDecimal.ZERO : req.maxSalary());
        entity.setDescription(req.description());
        entity.setStatus(req.status() == null ? 1 : req.status());
        if (id == null) {
            jobGradeMapper.insert(entity);
        } else {
            jobGradeMapper.updateById(entity);
        }
        return entity.getId();
    }

    @Transactional
    public void deleteGrade(Long id) {
        requireGrade(id);
        jobGradeMapper.deleteById(id);
    }

    private JobFamily requireFamily(Long id) {
        JobFamily family = jobFamilyMapper.selectById(id);
        if (family == null) {
            throw new BizException(404, "职位族不存在");
        }
        return family;
    }

    private JobGrade requireGrade(Long id) {
        JobGrade grade = jobGradeMapper.selectById(id);
        if (grade == null) {
            throw new BizException(404, "职级不存在");
        }
        return grade;
    }

    private List<Department> visibleDepartments(CurrentUser user) {
        var wrapper = Wrappers.<Department>lambdaQuery()
                .eq(Department::getStatus, 1)
                .orderByAsc(Department::getSortNo);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(Department::getId, user.deptId());
        }
        return departmentMapper.selectList(wrapper);
    }

    private BigDecimal rate(int onboard, int headcount) {
        if (headcount <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(onboard)
                .divide(BigDecimal.valueOf(headcount), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .setScale(1, RoundingMode.HALF_UP);
    }

    private static class Node {
        private final Department dept;
        private final int headcount;
        private final int onboard;
        private final long keyCount;
        private final String leaderName;
        private final List<Node> children = new ArrayList<>();

        Node(Department dept, int headcount, int onboard, long keyCount, String leaderName) {
            this.dept = dept;
            this.headcount = headcount;
            this.onboard = onboard;
            this.keyCount = keyCount;
            this.leaderName = leaderName;
        }

        OrgExtDtos.OrgNode toRecord() {
            int gap = Math.max(0, headcount - onboard);
            BigDecimal rate = headcount <= 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(onboard)
                    .divide(BigDecimal.valueOf(headcount), 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);
            List<OrgExtDtos.OrgNode> childRecords = children.stream()
                    .sorted(Comparator.comparing(n -> n.dept.getSortNo() == null ? 0 : n.dept.getSortNo()))
                    .map(Node::toRecord).toList();
            return new OrgExtDtos.OrgNode(
                    dept.getId(), dept.getParentId(), dept.getDeptCode(), dept.getDeptName(),
                    dept.getLeaderId(), leaderName, headcount, onboard, gap, keyCount, rate, childRecords);
        }
    }
}
