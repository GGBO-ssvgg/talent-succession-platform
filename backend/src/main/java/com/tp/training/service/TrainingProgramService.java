package com.tp.training.service;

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
import com.tp.system.CurrentUser;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.entity.TrainingAttendance;
import com.tp.training.entity.TrainingEnrollment;
import com.tp.training.entity.TrainingEvaluation;
import com.tp.training.entity.TrainingProgram;
import com.tp.training.entity.TrainingSession;
import com.tp.training.entity.Course;
import com.tp.training.mapper.CourseMapper;
import com.tp.training.mapper.TrainingAttendanceMapper;
import com.tp.training.mapper.TrainingEnrollmentMapper;
import com.tp.training.mapper.TrainingEvaluationMapper;
import com.tp.training.mapper.TrainingProgramMapper;
import com.tp.training.mapper.TrainingSessionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 培训项目：项目/场次/报名/签到。 */
@Service
public class TrainingProgramService {

    private final TrainingProgramMapper programMapper;
    private final TrainingSessionMapper sessionMapper;
    private final TrainingEnrollmentMapper enrollmentMapper;
    private final TrainingAttendanceMapper attendanceMapper;
    private final TrainingEvaluationMapper evaluationMapper;
    private final CourseMapper courseMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;

    public TrainingProgramService(TrainingProgramMapper programMapper,
                                  TrainingSessionMapper sessionMapper,
                                  TrainingEnrollmentMapper enrollmentMapper,
                                  TrainingAttendanceMapper attendanceMapper,
                                  TrainingEvaluationMapper evaluationMapper,
                                  CourseMapper courseMapper,
                                  EmployeeMapper employeeMapper,
                                  DepartmentMapper departmentMapper,
                                  PositionMapper positionMapper) {
        this.programMapper = programMapper;
        this.sessionMapper = sessionMapper;
        this.enrollmentMapper = enrollmentMapper;
        this.attendanceMapper = attendanceMapper;
        this.evaluationMapper = evaluationMapper;
        this.courseMapper = courseMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
    }

    public PageResult<TrainingS2Dtos.ProgramVO> programs(TrainingS2Dtos.ProgramQuery q, CurrentUser user) {
        var wrapper = Wrappers.<TrainingProgram>lambdaQuery()
                .eq(q.getStatus() != null, TrainingProgram::getStatus, q.getStatus())
                .eq(q.getDeptId() != null, TrainingProgram::getDeptId, q.getDeptId())
                .and(StringUtils.hasText(q.getKeyword()), w -> w
                        .like(TrainingProgram::getProgramName, q.getKeyword())
                        .or().like(TrainingProgram::getProgramNo, q.getKeyword()))
                .orderByDesc(TrainingProgram::getStartDate)
                .orderByDesc(TrainingProgram::getId);
        ScopeHelper.apply(wrapper, TrainingProgram::getDeptId, TrainingProgram::getDeptId, user);
        Page<TrainingProgram> page = programMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        return PageResult.of(page, toProgramVOs(page.getRecords()));
    }

    @Transactional
    public Long saveProgram(Long id, TrainingS2Dtos.ProgramSaveRequest req, CurrentUser user) {
        if (req.startDate().isAfter(req.endDate())) {
            throw new BizException(400, "开始日期不能晚于结束日期");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(req.deptId(), user.deptId())) {
            throw new BizException(403, "只能维护本部门培训项目");
        }
        TrainingProgram program = id == null ? new TrainingProgram() : requireProgram(id, user);
        program.setProgramName(req.programName().trim());
        program.setProgramType(StringUtils.hasText(req.programType()) ? req.programType() : "INNER");
        program.setDeptId(req.deptId());
        program.setCourseId(req.courseId());
        program.setTrainer(req.trainer());
        program.setStartDate(req.startDate());
        program.setEndDate(req.endDate());
        program.setLocation(req.location());
        program.setBudget(req.budget() == null ? BigDecimal.ZERO : req.budget());
        program.setActualCost(req.actualCost() == null ? BigDecimal.ZERO : req.actualCost());
        program.setTargetNum(req.targetNum() == null ? 20 : req.targetNum());
        program.setStatus(req.status() == null ? 0 : req.status());
        program.setDescription(req.description());
        if (id == null) {
            String code = StringUtils.hasText(req.programNo()) ? req.programNo().trim() : nextProgramNo();
            TrainingProgram exists = programMapper.selectOne(Wrappers.<TrainingProgram>lambdaQuery()
                    .eq(TrainingProgram::getProgramNo, code));
            if (exists != null) {
                throw new BizException(2003, "项目编号已存在");
            }
            program.setProgramNo(code);
            program.setOwnerId(user.id());
            program.setEnrolledNum(0);
            programMapper.insert(program);
        } else {
            programMapper.updateById(program);
        }
        return program.getId();
    }

    @Transactional
    public void closeProgram(Long id, CurrentUser user) {
        TrainingProgram program = requireProgram(id, user);
        if (program.getStatus() != null && program.getStatus() == 3) {
            throw new BizException(400, "培训项目已结项");
        }
        program.setStatus(3);
        if (program.getEndDate() == null || program.getEndDate().isAfter(LocalDate.now())) {
            program.setEndDate(LocalDate.now());
        }
        programMapper.updateById(program);
    }

    public List<TrainingS2Dtos.SessionVO> sessions(Long programId, CurrentUser user) {
        requireProgram(programId, user);
        Map<Long, String> courseNames = courseNames();
        return sessionMapper.selectList(Wrappers.<TrainingSession>lambdaQuery()
                        .eq(TrainingSession::getProgramId, programId)
                        .orderByAsc(TrainingSession::getStartTime))
                .stream().map(s -> new TrainingS2Dtos.SessionVO(
                        s.getId(), s.getProgramId(), s.getSessionNo(), s.getSessionName(), s.getCourseId(),
                        courseNames.getOrDefault(s.getCourseId(), ""), s.getTrainer(), s.getStartTime(),
                        s.getEndTime(), s.getLocation(), s.getHours(), s.getStatus())).toList();
    }

    @Transactional
    public Long saveSession(Long programId, Long id, TrainingS2Dtos.SessionSaveRequest req, CurrentUser user) {
        requireProgram(programId, user);
        if (req.startTime().isAfter(req.endTime())) {
            throw new BizException(400, "场次开始时间不能晚于结束时间");
        }
        TrainingSession owner = sessionMapper.selectOne(Wrappers.<TrainingSession>lambdaQuery()
                .eq(TrainingSession::getProgramId, programId)
                .eq(TrainingSession::getSessionNo, req.sessionNo().trim()));
        if (owner != null && !owner.getId().equals(id)) {
            throw new BizException(2003, "同一项目下场次编号已存在");
        }
        TrainingSession session = id == null ? new TrainingSession() : requireSession(id, programId);
        session.setProgramId(programId);
        session.setSessionNo(req.sessionNo().trim());
        session.setSessionName(req.sessionName().trim());
        session.setCourseId(req.courseId());
        session.setTrainer(req.trainer());
        session.setStartTime(req.startTime());
        session.setEndTime(req.endTime());
        session.setLocation(req.location());
        session.setHours(req.hours() == null ? BigDecimal.ZERO : req.hours());
        session.setStatus(req.status() == null ? 0 : req.status());
        if (id == null) {
            sessionMapper.insert(session);
        } else {
            sessionMapper.updateById(session);
        }
        return session.getId();
    }

    public PageResult<TrainingS2Dtos.EnrollmentVO> enrollments(Long programId,
                                                               TrainingS2Dtos.EnrollmentQuery q,
                                                               CurrentUser user) {
        requireProgram(programId, user);
        var wrapper = Wrappers.<TrainingEnrollment>lambdaQuery()
                .eq(TrainingEnrollment::getProgramId, programId)
                .eq(q.getStatus() != null, TrainingEnrollment::getStatus, q.getStatus())
                .eq(q.getDeptId() != null, TrainingEnrollment::getDeptId, q.getDeptId())
                .like(StringUtils.hasText(q.getKeyword()), TrainingEnrollment::getEmployeeName, q.getKeyword())
                .orderByAsc(TrainingEnrollment::getStatus)
                .orderByAsc(TrainingEnrollment::getId);
        ScopeHelper.apply(wrapper, TrainingEnrollment::getDeptId, TrainingEnrollment::getEmployeeId, user);
        Page<TrainingEnrollment> page = enrollmentMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        Map<Long, Employee> employees = page.getRecords().isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(page.getRecords().stream()
                        .map(TrainingEnrollment::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        Map<Long, String> deptNames = departmentNames();

        return PageResult.of(page, page.getRecords().stream().map(e -> {
            Employee emp = employees.get(e.getEmployeeId());
            Position pos = emp == null ? null : positions.get(emp.getPositionId());
            return new TrainingS2Dtos.EnrollmentVO(
                    e.getId(), e.getProgramId(), e.getEmployeeId(), emp == null ? "" : emp.getEmployeeNo(),
                    e.getEmployeeName(), e.getDeptId(), deptNames.getOrDefault(e.getDeptId(), ""),
                    pos == null ? "" : pos.getPositionName(), e.getSource(), e.getEnrollTime(),
                    e.getStatus(), e.getScore(), e.getCompletedAt(), e.getRemark());
        }).toList());
    }

    @Transactional
    public Long enroll(Long programId, TrainingS2Dtos.EnrollRequest req, CurrentUser user) {
        TrainingProgram program = requireProgram(programId, user);
        if (program.getStatus() != null && (program.getStatus() == 3 || program.getStatus() == 4)) {
            throw new BizException(400, "项目已结项或已取消，不能继续报名");
        }
        Employee employee = visibleEmployee(req.employeeId(), user);
        TrainingEnrollment exists = enrollmentMapper.selectOne(Wrappers.<TrainingEnrollment>lambdaQuery()
                .eq(TrainingEnrollment::getProgramId, programId)
                .eq(TrainingEnrollment::getEmployeeId, employee.getId())
                .last("LIMIT 1"));
        if (exists != null) {
            throw new BizException(2003, "该员工已报名本项目");
        }
        TrainingEnrollment enrollment = new TrainingEnrollment();
        enrollment.setProgramId(programId);
        enrollment.setEmployeeId(employee.getId());
        enrollment.setDeptId(employee.getDeptId());
        enrollment.setEmployeeName(employee.getName());
        enrollment.setSource(StringUtils.hasText(req.source()) ? req.source() : "ASSIGN");
        enrollment.setEnrollTime(LocalDateTime.now());
        enrollment.setStatus(1);
        enrollment.setRemark(req.remark());
        enrollmentMapper.insert(enrollment);
        refreshEnrolled(programId);
        return enrollment.getId();
    }

    public List<TrainingS2Dtos.AttendanceVO> attendance(Long sessionId, CurrentUser user) {
        TrainingSession session = requireSession(sessionId, null);
        requireProgram(session.getProgramId(), user);
        var wrapper = Wrappers.<TrainingAttendance>lambdaQuery()
                .eq(TrainingAttendance::getSessionId, sessionId)
                .orderByAsc(TrainingAttendance::getEmployeeId);
        ScopeHelper.apply(wrapper, TrainingAttendance::getDeptId, TrainingAttendance::getEmployeeId, user);
        return attendanceMapper.selectList(wrapper).stream()
                .map(a -> new TrainingS2Dtos.AttendanceVO(a.getId(), a.getSessionId(), a.getEmployeeId(),
                        a.getEmployeeName(), a.getStatus(), a.getCheckinTime(), a.getRemark()))
                .toList();
    }

    @Transactional
    public int saveAttendance(Long sessionId, TrainingS2Dtos.AttendanceRequest req, CurrentUser user) {
        TrainingSession session = requireSession(sessionId, null);
        requireProgram(session.getProgramId(), user);
        if (req == null || req.items() == null || req.items().isEmpty()) {
            return 0;
        }
        int saved = 0;
        for (TrainingS2Dtos.AttendanceItem item : req.items()) {
            TrainingAttendance attendance = attendanceMapper.selectOne(Wrappers.<TrainingAttendance>lambdaQuery()
                    .eq(TrainingAttendance::getSessionId, sessionId)
                    .eq(TrainingAttendance::getEmployeeId, item.employeeId())
                    .last("LIMIT 1"));
            if (attendance == null) {
                Employee employee = visibleEmployee(item.employeeId(), user);
                attendance = new TrainingAttendance();
                attendance.setSessionId(sessionId);
                attendance.setProgramId(session.getProgramId());
                attendance.setEmployeeId(employee.getId());
                attendance.setDeptId(employee.getDeptId());
                attendance.setEmployeeName(employee.getName());
            }
            attendance.setStatus(item.status());
            attendance.setRemark(item.remark());
            attendance.setCheckinTime(item.status() == 1 || item.status() == 2
                    ? LocalDateTime.now() : null);
            if (attendance.getId() == null) {
                attendanceMapper.insert(attendance);
            } else {
                attendanceMapper.updateById(attendance);
            }
            saved++;
        }
        return saved;
    }

    // ---------- 内部 ----------

    private List<TrainingS2Dtos.ProgramVO> toProgramVOs(List<TrainingProgram> programs) {
        if (programs.isEmpty()) {
            return List.of();
        }
        Map<Long, String> deptNames = departmentNames();
        Map<Long, String> courseNames = courseNames();
        Map<Long, Long> sessions = sessionMapper.selectList(Wrappers.<TrainingSession>lambdaQuery()
                        .in(TrainingSession::getProgramId, programs.stream().map(TrainingProgram::getId).toList()))
                .stream().collect(Collectors.groupingBy(TrainingSession::getProgramId, Collectors.counting()));
        Map<Long, Long> evaluations = evaluationMapper.selectList(Wrappers.<TrainingEvaluation>lambdaQuery()
                        .in(TrainingEvaluation::getProgramId, programs.stream().map(TrainingProgram::getId).toList()))
                .stream().collect(Collectors.groupingBy(TrainingEvaluation::getProgramId, Collectors.counting()));
        return programs.stream().map(p -> new TrainingS2Dtos.ProgramVO(
                p.getId(), p.getProgramNo(), p.getProgramName(), p.getProgramType(), p.getDeptId(),
                deptNames.getOrDefault(p.getDeptId(), ""), p.getCourseId(),
                courseNames.getOrDefault(p.getCourseId(), ""), p.getOwnerId(),
                p.getTrainer(), p.getStartDate(), p.getEndDate(), p.getLocation(), p.getBudget(),
                p.getActualCost(), p.getTargetNum(), p.getEnrolledNum(), p.getStatus(), p.getDescription(),
                sessions.getOrDefault(p.getId(), 0L), evaluations.getOrDefault(p.getId(), 0L))).toList();
    }

    private void refreshEnrolled(Long programId) {
        TrainingProgram program = programMapper.selectById(programId);
        if (program == null) {
            return;
        }
        Long count = enrollmentMapper.selectCount(Wrappers.<TrainingEnrollment>lambdaQuery()
                .eq(TrainingEnrollment::getProgramId, programId)
                .in(TrainingEnrollment::getStatus, 1, 2, 4));
        program.setEnrolledNum(count == null ? 0 : count.intValue());
        programMapper.updateById(program);
    }

    private TrainingProgram requireProgram(Long id, CurrentUser user) {
        TrainingProgram program = programMapper.selectById(id);
        if (program == null) {
            throw new BizException(404, "培训项目不存在");
        }
        if (user != null && user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !Objects.equals(user.deptId(), program.getDeptId())) {
                throw new BizException(403, "无权访问其他部门培训项目");
            }
            if (user.dataScope() == 3 && user.employeeId() == null) {
                throw new BizException(403, "无权访问培训项目");
            }
        }
        return program;
    }

    private TrainingSession requireSession(Long id, Long programId) {
        TrainingSession session = sessionMapper.selectById(id);
        if (session == null || (programId != null && !session.getProgramId().equals(programId))) {
            throw new BizException(404, "培训场次不存在");
        }
        return session;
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

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }

    private Map<Long, String> courseNames() {
        return courseMapper.selectList(null).stream()
                .collect(Collectors.toMap(Course::getId, Course::getCourseName, (a, b) -> a));
    }

    private String nextProgramNo() {
        return "PX" + LocalDate.now().getYear()
                + String.format("%03d", (programMapper.selectCount(null) + 1) % 1000);
    }
}
