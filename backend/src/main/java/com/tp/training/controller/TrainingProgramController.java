package com.tp.training.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.service.TrainingProgramService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/training")
public class TrainingProgramController {

    private final TrainingProgramService programService;
    private final CurrentUserService currentUserService;

    public TrainingProgramController(TrainingProgramService programService,
                                     CurrentUserService currentUserService) {
        this.programService = programService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/programs")
    @SaCheckPermission("training:program:list")
    public R<PageResult<TrainingS2Dtos.ProgramVO>> programs(TrainingS2Dtos.ProgramQuery query) {
        return R.ok(programService.programs(query, currentUserService.current()));
    }

    @PostMapping("/programs")
    @SaCheckPermission("training:program:manage")
    public R<Long> createProgram(@Valid @RequestBody TrainingS2Dtos.ProgramSaveRequest req) {
        return R.ok(programService.saveProgram(null, req, currentUserService.current()));
    }

    @PutMapping("/programs/{id}")
    @SaCheckPermission("training:program:manage")
    public R<Long> updateProgram(@PathVariable Long id,
                                 @Valid @RequestBody TrainingS2Dtos.ProgramSaveRequest req) {
        return R.ok(programService.saveProgram(id, req, currentUserService.current()));
    }

    @PostMapping("/programs/{id}/close")
    @SaCheckPermission("training:program:manage")
    public R<Void> closeProgram(@PathVariable Long id) {
        programService.closeProgram(id, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/programs/{id}/sessions")
    @SaCheckPermission("training:program:list")
    public R<List<TrainingS2Dtos.SessionVO>> sessions(@PathVariable Long id) {
        return R.ok(programService.sessions(id, currentUserService.current()));
    }

    @PostMapping("/programs/{id}/sessions")
    @SaCheckPermission("training:program:manage")
    public R<Long> createSession(@PathVariable Long id,
                                 @Valid @RequestBody TrainingS2Dtos.SessionSaveRequest req) {
        return R.ok(programService.saveSession(id, null, req, currentUserService.current()));
    }

    @PutMapping("/programs/{id}/sessions/{sessionId}")
    @SaCheckPermission("training:program:manage")
    public R<Long> updateSession(@PathVariable Long id,
                                 @PathVariable Long sessionId,
                                 @Valid @RequestBody TrainingS2Dtos.SessionSaveRequest req) {
        return R.ok(programService.saveSession(id, sessionId, req, currentUserService.current()));
    }

    @GetMapping("/programs/{id}/enrollments")
    @SaCheckPermission("training:program:list")
    public R<PageResult<TrainingS2Dtos.EnrollmentVO>> enrollments(
            @PathVariable Long id, TrainingS2Dtos.EnrollmentQuery query) {
        return R.ok(programService.enrollments(id, query, currentUserService.current()));
    }

    @PostMapping("/programs/{id}/enroll")
    @SaCheckPermission("training:program:manage")
    public R<Long> enroll(@PathVariable Long id,
                          @Valid @RequestBody TrainingS2Dtos.EnrollRequest req) {
        return R.ok(programService.enroll(id, req, currentUserService.current()));
    }

    @GetMapping("/sessions/{id}/attendance")
    @SaCheckPermission("training:program:list")
    public R<List<TrainingS2Dtos.AttendanceVO>> attendance(@PathVariable Long id) {
        return R.ok(programService.attendance(id, currentUserService.current()));
    }

    @PostMapping("/sessions/{id}/attendance")
    @SaCheckPermission("training:program:manage")
    public R<Integer> saveAttendance(@PathVariable Long id,
                                     @RequestBody TrainingS2Dtos.AttendanceRequest req) {
        return R.ok(programService.saveAttendance(id, req, currentUserService.current()));
    }
}
