package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.dto.MovementDtos;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeJobHistory;
import com.tp.archive.entity.EmployeeMovement;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeJobHistoryMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeMovementMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 员工异动闭环：草稿 → 审批中 → 已生效 / 已撤销。 */
@Service
public class MovementService {

    private static final Set<String> TYPES = Set.of("ONBOARD", "REGULAR", "TRANSFER", "PROMOTION", "LEAVE");

    private final EmployeeMovementMapper movementMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final EmployeeJobHistoryMapper jobHistoryMapper;

    public MovementService(EmployeeMovementMapper movementMapper,
                           EmployeeMapper employeeMapper,
                           DepartmentMapper departmentMapper,
                           PositionMapper positionMapper,
                           EmployeeJobHistoryMapper jobHistoryMapper) {
        this.movementMapper = movementMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
        this.jobHistoryMapper = jobHistoryMapper;
    }

    public PageResult<MovementDtos.MovementVO> page(MovementDtos.MovementQuery q, CurrentUser user) {
        var wrapper = Wrappers.<EmployeeMovement>lambdaQuery()
                .eq(q.getMovementType() != null && !q.getMovementType().isBlank(),
                        EmployeeMovement::getMovementType, q.getMovementType())
                .eq(q.getStatus() != null, EmployeeMovement::getStatus, q.getStatus())
                .and(q.getKeyword() != null && !q.getKeyword().isBlank(), w -> w
                        .like(EmployeeMovement::getMovementNo, q.getKeyword())
                        .or().like(EmployeeMovement::getEmployeeName, q.getKeyword()))
                .orderByDesc(EmployeeMovement::getCreateTime);
        ScopeHelper.apply(wrapper, EmployeeMovement::getToDeptId, EmployeeMovement::getEmployeeId, user);
        Page<EmployeeMovement> page = movementMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    @Transactional
    public Long create(MovementDtos.MovementSaveRequest req, CurrentUser user) {
        if (!TYPES.contains(req.movementType())) {
            throw new BizException(400, "不支持的异动类型");
        }
        Employee employee = visibleEmployee(req.employeeId(), user);
        EmployeeMovement m = new EmployeeMovement();
        m.setMovementNo("YD" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(10, 99));
        m.setEmployeeId(employee.getId());
        m.setEmployeeName(employee.getName());
        m.setMovementType(req.movementType());
        m.setFromDeptId(employee.getDeptId());
        m.setFromPositionId(employee.getPositionId());
        m.setToDeptId(req.toDeptId() == null ? employee.getDeptId() : req.toDeptId());
        m.setToPositionId(req.toPositionId() == null ? employee.getPositionId() : req.toPositionId());
        m.setToGradeCode(req.toGradeCode());
        m.setEffectiveDate(req.effectiveDate());
        m.setReason(req.reason());
        m.setRemark(req.remark());
        m.setStatus(0);
        m.setApplicantId(user.id());
        movementMapper.insert(m);
        return m.getId();
    }

    @Transactional
    public void update(Long id, MovementDtos.MovementSaveRequest req, CurrentUser user) {
        EmployeeMovement m = requireVisible(id, user);
        if (m.getStatus() != 0) {
            throw new BizException(400, "只有草稿状态可以修改");
        }
        Employee employee = visibleEmployee(req.employeeId(), user);
        m.setEmployeeId(employee.getId());
        m.setEmployeeName(employee.getName());
        m.setFromDeptId(employee.getDeptId());
        m.setFromPositionId(employee.getPositionId());
        m.setMovementType(req.movementType());
        m.setToDeptId(req.toDeptId());
        m.setToPositionId(req.toPositionId());
        m.setToGradeCode(req.toGradeCode());
        m.setEffectiveDate(req.effectiveDate());
        m.setReason(req.reason());
        m.setRemark(req.remark());
        movementMapper.updateById(m);
    }

    @Transactional
    public void submit(Long id, CurrentUser user) {
        EmployeeMovement m = requireVisible(id, user);
        if (m.getStatus() != 0) {
            throw new BizException(400, "只有草稿可以提交");
        }
        m.setStatus(1);
        movementMapper.updateById(m);
    }

    /** 审批通过并立即生效：回写员工部门/岗位/状态，关闭旧任职记录并新增一条。 */
    @Transactional
    public void approve(Long id, CurrentUser user) {
        EmployeeMovement m = requireVisible(id, user);
        if (m.getStatus() != 1) {
            throw new BizException(400, "只有审批中的单据可以审批");
        }
        apply(m, user);
        m.setStatus(2);
        m.setApproverId(user.id());
        m.setApproveTime(LocalDateTime.now());
        movementMapper.updateById(m);
    }

    @Transactional
    public void effective(Long id, CurrentUser user) {
        EmployeeMovement m = requireVisible(id, user);
        if (m.getStatus() == 2) {
            return;
        }
        if (m.getStatus() != 1) {
            throw new BizException(400, "只有审批中的单据可以生效");
        }
        apply(m, user);
        m.setStatus(2);
        m.setApproverId(user.id());
        m.setApproveTime(LocalDateTime.now());
        movementMapper.updateById(m);
    }

    @Transactional
    public void cancel(Long id, CurrentUser user) {
        EmployeeMovement m = requireVisible(id, user);
        if (m.getStatus() == 2 || m.getStatus() == 3) {
            throw new BizException(400, "已生效或已撤销的单据不能撤销");
        }
        m.setStatus(3);
        movementMapper.updateById(m);
    }

    private void apply(EmployeeMovement m, CurrentUser user) {
        Employee employee = employeeMapper.selectById(m.getEmployeeId());
        if (employee == null) {
            throw new BizException(404, "员工不存在");
        }
        if ("LEAVE".equals(m.getMovementType())) {
            employee.setStatus(3);
            employee.setLeaveDate(m.getEffectiveDate());
        } else {
            employee.setDeptId(m.getToDeptId());
            employee.setPositionId(m.getToPositionId());
            if ("ONBOARD".equals(m.getMovementType()) || "REGULAR".equals(m.getMovementType())) {
                employee.setStatus(1);
            }
        }
        employeeMapper.updateById(employee);

        EmployeeJobHistory open = jobHistoryMapper.selectOne(Wrappers.<EmployeeJobHistory>lambdaQuery()
                .eq(EmployeeJobHistory::getEmployeeId, employee.getId())
                .isNull(EmployeeJobHistory::getEndDate)
                .orderByDesc(EmployeeJobHistory::getStartDate)
                .last("LIMIT 1"));
        if (open != null) {
            open.setEndDate(m.getEffectiveDate().minusDays(1));
            jobHistoryMapper.updateById(open);
        }
        if (!"LEAVE".equals(m.getMovementType())) {
            EmployeeJobHistory history = new EmployeeJobHistory();
            history.setEmployeeId(employee.getId());
            history.setDeptId(m.getToDeptId());
            history.setPositionId(m.getToPositionId());
            history.setGradeCode(m.getToGradeCode());
            history.setStartDate(m.getEffectiveDate());
            history.setChangeType(m.getMovementType());
            history.setRemark("异动单 " + m.getMovementNo() + " 生效");
            jobHistoryMapper.insert(history);
        }
    }

    private EmployeeMovement requireVisible(Long id, CurrentUser user) {
        EmployeeMovement m = movementMapper.selectById(id);
        if (m == null) {
            throw new BizException(404, "异动单不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(m.getToDeptId())) {
                throw new BizException(403, "无权访问其他部门异动单");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(m.getEmployeeId()))) {
                throw new BizException(403, "无权访问他人异动单");
            }
        }
        return m;
    }

    private Employee visibleEmployee(Long id, CurrentUser user) {
        Employee employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw new BizException(404, "员工不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1 && !user.deptId().equals(employee.getDeptId())) {
            throw new BizException(403, "无权操作其他部门员工");
        }
        return employee;
    }

    private List<MovementDtos.MovementVO> toVOs(List<EmployeeMovement> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, String> posNames = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName, (a, b) -> a));
        return rows.stream().map(m -> new MovementDtos.MovementVO(
                m.getId(), m.getMovementNo(), m.getEmployeeId(), m.getEmployeeName(), m.getMovementType(),
                deptNames.getOrDefault(m.getFromDeptId(), ""), deptNames.getOrDefault(m.getToDeptId(), ""),
                posNames.getOrDefault(m.getFromPositionId(), ""), posNames.getOrDefault(m.getToPositionId(), ""),
                m.getFromGradeCode(), m.getToGradeCode(), m.getEffectiveDate(), m.getReason(),
                m.getStatus(), m.getApproveTime(), m.getCreateTime()
        )).toList();
    }
}
