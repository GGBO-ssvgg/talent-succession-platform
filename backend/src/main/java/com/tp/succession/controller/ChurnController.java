package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.succession.dto.PoolChurnDtos.ChurnRuleSaveRequest;
import com.tp.succession.dto.PoolChurnDtos.ChurnRuleVO;
import com.tp.succession.dto.PoolChurnDtos.ChurnWarningVO;
import com.tp.succession.dto.PoolChurnDtos.HandleRequest;
import com.tp.succession.dto.PoolChurnDtos.ScanResult;
import com.tp.succession.dto.PoolChurnDtos.WarningLogVO;
import com.tp.succession.service.ChurnService;
import com.tp.system.CurrentUserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/succession/churn")
public class ChurnController {

    private final ChurnService churnService;
    private final CurrentUserService currentUserService;

    public ChurnController(ChurnService churnService, CurrentUserService currentUserService) {
        this.churnService = churnService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/rules")
    @SaCheckPermission("churn:list")
    public R<List<ChurnRuleVO>> rules() {
        return R.ok(churnService.rules());
    }

    @PostMapping("/rules")
    @SaCheckPermission("churn:rule:manage")
    public R<Long> createRule(@Valid @RequestBody ChurnRuleSaveRequest req) {
        return R.ok(churnService.saveRule(null, req));
    }

    @PutMapping("/rules/{id}")
    @SaCheckPermission("churn:rule:manage")
    public R<Long> updateRule(@PathVariable Long id, @Valid @RequestBody ChurnRuleSaveRequest req) {
        return R.ok(churnService.saveRule(id, req));
    }

    @DeleteMapping("/rules/{id}")
    @SaCheckPermission("churn:rule:manage")
    public R<Void> deleteRule(@PathVariable Long id) {
        churnService.deleteRule(id);
        return R.ok();
    }

    @PostMapping("/scan")
    @SaCheckPermission("churn:manage")
    public R<ScanResult> scan() {
        return R.ok(churnService.scan(currentUserService.current()));
    }

    @GetMapping("/warnings")
    @SaCheckPermission("churn:list")
    public R<List<ChurnWarningVO>> warnings(@RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) Integer level) {
        return R.ok(churnService.warnings(currentUserService.current(), status, level));
    }

    @GetMapping("/warnings/export")
    @SaCheckPermission("churn:list")
    public void exportWarnings(@RequestParam(required = false) Integer status,
                               @RequestParam(required = false) Integer level,
                               HttpServletResponse response) {
        churnService.exportWarnings(currentUserService.current(), status, level, response);
    }

    @PostMapping("/warnings/{id}/handle")
    @SaCheckPermission("churn:manage")
    public R<Void> handle(@PathVariable Long id, @Valid @RequestBody HandleRequest req) {
        churnService.handle(id, req.status(), req.remark(), currentUserService.current());
        return R.ok();
    }

    @GetMapping("/warnings/{id}/logs")
    @SaCheckPermission("churn:list")
    public R<List<WarningLogVO>> logs(@PathVariable Long id) {
        return R.ok(churnService.logs(id, currentUserService.current()));
    }
}
