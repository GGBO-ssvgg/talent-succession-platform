package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.succession.dto.SuccessionDtos.CandidateLogVO;
import com.tp.succession.dto.SuccessionDtos.CandidateStatusRequest;
import com.tp.succession.dto.SuccessionDtos.CandidateVO;
import com.tp.succession.dto.SuccessionDtos.CompetencyItem;
import com.tp.succession.dto.SuccessionDtos.CompetencySaveRequest;
import com.tp.succession.dto.SuccessionDtos.CompetencyVO;
import com.tp.succession.dto.SuccessionDtos.GenerateResult;
import com.tp.succession.dto.SuccessionDtos.KeyPositionSaveRequest;
import com.tp.succession.dto.SuccessionDtos.KeyPositionVO;
import com.tp.succession.dto.SuccessionDtos.RiskAssessResult;
import com.tp.succession.dto.SuccessionDtos.RiskVO;
import com.tp.succession.service.SuccessionService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/succession")
public class SuccessionController {

    private final SuccessionService successionService;
    private final CurrentUserService currentUserService;

    public SuccessionController(SuccessionService successionService,
                                CurrentUserService currentUserService) {
        this.successionService = successionService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/key-positions")
    @SaCheckPermission("succession:list")
    public R<List<KeyPositionVO>> list() {
        return R.ok(successionService.list(currentUserService.current()));
    }

    @PostMapping("/key-positions")
    @SaCheckPermission("succession:manage")
    public R<Long> create(@Valid @RequestBody KeyPositionSaveRequest req) {
        return R.ok(successionService.create(req, currentUserService.current()));
    }

    @PutMapping("/key-positions/{id}")
    @SaCheckPermission("succession:manage")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody KeyPositionSaveRequest req) {
        successionService.update(id, req);
        return R.ok();
    }

    @DeleteMapping("/key-positions/{id}")
    @SaCheckPermission("succession:manage")
    public R<Void> delete(@PathVariable Long id) {
        successionService.delete(id);
        return R.ok();
    }

    @GetMapping("/key-positions/{id}/competencies")
    @SaCheckPermission("succession:list")
    public R<List<CompetencyVO>> competencies(@PathVariable Long id) {
        return R.ok(successionService.competencies(id, currentUserService.current()));
    }

    @PutMapping("/key-positions/{id}/competencies")
    @SaCheckPermission("succession:manage")
    public R<Void> saveCompetencies(@PathVariable Long id, @RequestBody CompetencySaveRequest req) {
        List<CompetencyItem> items = req == null ? List.of() : req.items();
        successionService.saveCompetencies(id, items);
        return R.ok();
    }

    @GetMapping("/key-positions/{id}/candidates")
    @SaCheckPermission("succession:list")
    public R<List<CandidateVO>> candidates(@PathVariable Long id) {
        return R.ok(successionService.candidates(id, currentUserService.current()));
    }

    @GetMapping("/key-positions/{id}/candidates/export")
    @SaCheckPermission("succession:list")
    public void exportCandidates(@PathVariable Long id, HttpServletResponse response) {
        successionService.exportCandidates(id, currentUserService.current(), response);
    }

    @PostMapping("/key-positions/{id}/candidates/generate")
    @SaCheckPermission("succession:manage")
    public R<GenerateResult> generate(@PathVariable Long id) {
        return R.ok(successionService.generate(id, currentUserService.current()));
    }

    /** 候选状态流转：2 确认接班 / 3 淘汰（必须写原因）/ 1 恢复候选。 */
    @PutMapping("/key-positions/{id}/candidates/{candidateId}/status")
    @SaCheckPermission("succession:manage")
    public R<Void> updateCandidateStatus(@PathVariable Long id,
                                         @PathVariable Long candidateId,
                                         @Valid @RequestBody CandidateStatusRequest req) {
        successionService.updateCandidateStatus(id, candidateId, req.status(), req.remark(),
                currentUserService.current());
        return R.ok();
    }

    @GetMapping("/key-positions/{id}/candidates/{candidateId}/logs")
    @SaCheckPermission("succession:list")
    public R<List<CandidateLogVO>> candidateLogs(@PathVariable Long id, @PathVariable Long candidateId) {
        return R.ok(successionService.candidateLogs(id, candidateId, currentUserService.current()));
    }

    @PostMapping("/key-positions/{id}/risk/assess")
    @SaCheckPermission("succession:manage")
    public R<RiskAssessResult> assessRisk(@PathVariable Long id) {
        return R.ok(successionService.assessRisk(id, currentUserService.current()));
    }

    @GetMapping("/risks")
    @SaCheckPermission("risk:list")
    public R<List<RiskVO>> risks() {
        return R.ok(successionService.risks(currentUserService.current()));
    }

    @GetMapping("/risks/export")
    @SaCheckPermission("risk:list")
    public void exportRisks(HttpServletResponse response) {
        successionService.exportRisks(currentUserService.current(), response);
    }
}
