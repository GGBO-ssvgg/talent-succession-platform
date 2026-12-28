package com.tp.promotion.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.promotion.dto.PromotionFlowDtos;
import com.tp.promotion.service.PromotionFlowService;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/promotion")
public class PromotionFlowController {

    private final PromotionFlowService flowService;
    private final CurrentUserService currentUserService;

    public PromotionFlowController(PromotionFlowService flowService,
                                   CurrentUserService currentUserService) {
        this.flowService = flowService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/flows")
    @SaCheckPermission("promotion:flow:manage")
    public R<PageResult<PromotionFlowDtos.FlowVO>> page(@RequestParam(defaultValue = "1") long pageNo,
                                                       @RequestParam(defaultValue = "10") long pageSize,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Integer status,
                                                       @RequestParam(required = false) Long deptId) {
        return R.ok(flowService.page(pageNo, pageSize, keyword, status, deptId,
                currentUserService.current()));
    }

    @PostMapping("/flows")
    @SaCheckPermission("promotion:flow:manage")
    public R<Long> create(@Valid @RequestBody PromotionFlowDtos.FlowSaveRequest req) {
        return R.ok(flowService.create(req, currentUserService.current()));
    }

    @GetMapping("/flows/{id}")
    @SaCheckPermission("promotion:flow:manage")
    public R<PromotionFlowDtos.FlowDetailVO> detail(@PathVariable Long id) {
        return R.ok(flowService.detail(id, currentUserService.current()));
    }

    @PostMapping("/flows/{id}/nodes/{nodeId}/complete")
    @SaCheckPermission("promotion:flow:manage")
    public R<Void> completeNode(@PathVariable Long id, @PathVariable Long nodeId,
                                @RequestBody(required = false) PromotionFlowDtos.NodeCompleteRequest req) {
        flowService.completeNode(id, nodeId, req, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/flows/{id}/terminate")
    @SaCheckPermission("promotion:flow:manage")
    public R<Void> terminate(@PathVariable Long id) {
        flowService.terminate(id, currentUserService.current());
        return R.ok();
    }
}
