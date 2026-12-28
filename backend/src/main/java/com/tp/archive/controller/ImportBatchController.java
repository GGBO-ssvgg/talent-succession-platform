package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.service.ImportBatchService;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/archive/import-batches")
public class ImportBatchController {

    private final ImportBatchService importBatchService;
    private final CurrentUserService currentUserService;

    public ImportBatchController(ImportBatchService importBatchService,
                                 CurrentUserService currentUserService) {
        this.importBatchService = importBatchService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission("import:batch:list")
    public R<PageResult<ArchiveS2Dtos.ImportBatchVO>> page(ArchiveS2Dtos.ImportBatchQuery query) {
        return R.ok(importBatchService.page(query, currentUserService.current()));
    }

    @GetMapping("/{id}/rows")
    @SaCheckPermission("import:batch:list")
    public R<List<ArchiveS2Dtos.ImportRowVO>> rows(@PathVariable Long id) {
        return R.ok(importBatchService.rows(id, currentUserService.current()));
    }
}
