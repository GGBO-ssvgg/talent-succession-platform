package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.archive.dto.MovementDtos;
import com.tp.archive.service.MovementService;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/archive/movements")
public class MovementController {

    private final MovementService movementService;
    private final CurrentUserService currentUserService;

    public MovementController(MovementService movementService, CurrentUserService currentUserService) {
        this.movementService = movementService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission("movement:list")
    public R<PageResult<MovementDtos.MovementVO>> page(MovementDtos.MovementQuery query) {
        return R.ok(movementService.page(query, currentUserService.current()));
    }

    @PostMapping
    @SaCheckPermission("movement:manage")
    public R<Long> create(@Valid @RequestBody MovementDtos.MovementSaveRequest req) {
        return R.ok(movementService.create(req, currentUserService.current()));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("movement:manage")
    public R<Void> update(@PathVariable Long id,
                          @Valid @RequestBody MovementDtos.MovementSaveRequest req) {
        movementService.update(id, req, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/{id}/submit")
    @SaCheckPermission("movement:manage")
    public R<Void> submit(@PathVariable Long id) {
        movementService.submit(id, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/{id}/approve")
    @SaCheckPermission("movement:manage")
    public R<Void> approve(@PathVariable Long id) {
        movementService.approve(id, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/{id}/effective")
    @SaCheckPermission("movement:manage")
    public R<Void> effective(@PathVariable Long id) {
        movementService.effective(id, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/{id}/cancel")
    @SaCheckPermission("movement:manage")
    public R<Void> cancel(@PathVariable Long id) {
        movementService.cancel(id, currentUserService.current());
        return R.ok();
    }
}
