package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.dto.OrgExtDtos;
import com.tp.archive.entity.JobFamily;
import com.tp.archive.service.OrgExtService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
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
@RequestMapping("/api/v1/org")
public class OrgExtController {

    private final OrgExtService orgExtService;
    private final CurrentUserService currentUserService;

    public OrgExtController(OrgExtService orgExtService, CurrentUserService currentUserService) {
        this.orgExtService = orgExtService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/tree")
    @SaCheckPermission(value = {"org:list", "employee:list"}, mode = SaMode.OR)
    public R<List<OrgExtDtos.OrgNode>> tree() {
        return R.ok(orgExtService.tree(currentUserService.current()));
    }

    @GetMapping("/headcount")
    @SaCheckPermission(value = {"org:list", "employee:list"}, mode = SaMode.OR)
    public R<List<OrgExtDtos.HeadcountRow>> headcount(@RequestParam(required = false) Integer year) {
        return R.ok(orgExtService.headcountRows(year, currentUserService.current()));
    }

    @PostMapping("/headcount/scan")
    @SaCheckPermission("org:manage")
    public R<List<OrgExtDtos.HeadcountRow>> scan(@RequestParam(required = false) Integer year) {
        return R.ok(orgExtService.scan(year, currentUserService.current()));
    }

    @PutMapping("/headcount/{deptId}")
    @SaCheckPermission("org:manage")
    public R<Void> updateHeadcount(@PathVariable Long deptId,
                                   @RequestParam(required = false) Integer year,
                                   @RequestBody OrgExtDtos.HeadcountUpdate req) {
        orgExtService.updateHeadcount(deptId, year, req, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/job-families")
    @SaCheckPermission(value = {"org:list", "position:frame:list"}, mode = SaMode.OR)
    public R<List<JobFamily>> jobFamilies() {
        return R.ok(orgExtService.jobFamilies());
    }

    @GetMapping("/grades")
    @SaCheckPermission(value = {"org:list", "position:frame:list"}, mode = SaMode.OR)
    public R<List<OrgExtDtos.GradeRow>> grades() {
        return R.ok(orgExtService.grades());
    }

    @GetMapping("/positions")
    @SaCheckPermission(value = {"position:list", "position:frame:list", "employee:list"}, mode = SaMode.OR)
    public R<List<ArchiveS2Dtos.PositionRow>> positions(ArchiveS2Dtos.PositionQuery query) {
        return R.ok(orgExtService.positions(query, currentUserService.current()));
    }

    @PostMapping("/job-families")
    @SaCheckPermission("position:frame:manage")
    public R<Long> createFamily(@RequestBody ArchiveS2Dtos.JobFamilyRequest req) {
        return R.ok(orgExtService.saveFamily(null, req));
    }

    @PutMapping("/job-families/{id}")
    @SaCheckPermission("position:frame:manage")
    public R<Long> updateFamily(@PathVariable Long id,
                                @RequestBody ArchiveS2Dtos.JobFamilyRequest req) {
        return R.ok(orgExtService.saveFamily(id, req));
    }

    @DeleteMapping("/job-families/{id}")
    @SaCheckPermission("position:frame:manage")
    public R<Void> deleteFamily(@PathVariable Long id) {
        orgExtService.deleteFamily(id);
        return R.ok();
    }

    @PostMapping("/grades")
    @SaCheckPermission("position:frame:manage")
    public R<Long> createGrade(@RequestBody ArchiveS2Dtos.JobGradeRequest req) {
        return R.ok(orgExtService.saveGrade(null, req));
    }

    @PutMapping("/grades/{id}")
    @SaCheckPermission("position:frame:manage")
    public R<Long> updateGrade(@PathVariable Long id,
                               @RequestBody ArchiveS2Dtos.JobGradeRequest req) {
        return R.ok(orgExtService.saveGrade(id, req));
    }

    @DeleteMapping("/grades/{id}")
    @SaCheckPermission("position:frame:manage")
    public R<Void> deleteGrade(@PathVariable Long id) {
        orgExtService.deleteGrade(id);
        return R.ok();
    }
}
