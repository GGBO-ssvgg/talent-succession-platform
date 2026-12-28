package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.dto.EmployeeExcelRow;
import com.tp.archive.dto.ImportResult;
import com.tp.archive.entity.ImportBatch;
import com.tp.archive.entity.ImportBatchRow;
import com.tp.archive.mapper.ImportBatchMapper;
import com.tp.archive.mapper.ImportBatchRowMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.system.CurrentUser;
import com.tp.system.entity.SysUser;
import com.tp.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 导入批次与失败行留痕（S2）。 */
@Service
public class ImportBatchService {

    private final ImportBatchMapper batchMapper;
    private final ImportBatchRowMapper rowMapper;
    private final SysUserMapper userMapper;

    public ImportBatchService(ImportBatchMapper batchMapper,
                              ImportBatchRowMapper rowMapper,
                              SysUserMapper userMapper) {
        this.batchMapper = batchMapper;
        this.rowMapper = rowMapper;
        this.userMapper = userMapper;
    }

    public PageResult<ArchiveS2Dtos.ImportBatchVO> page(ArchiveS2Dtos.ImportBatchQuery q, CurrentUser user) {
        var wrapper = Wrappers.<ImportBatch>lambdaQuery()
                .eq(StringUtils.hasText(q.getBizType()), ImportBatch::getBizType, q.getBizType())
                .eq(q.getStatus() != null, ImportBatch::getStatus, q.getStatus())
                .and(StringUtils.hasText(q.getKeyword()), w -> w
                        .like(ImportBatch::getBatchNo, q.getKeyword())
                        .or().like(ImportBatch::getFileName, q.getKeyword()))
                .orderByDesc(ImportBatch::getId);
        // 导入批次不含 dept_id：非全量范围只看本人创建的批次
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(ImportBatch::getOperatorId, user.id());
        }
        Page<ImportBatch> page = batchMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        return PageResult.of(page, page.getRecords().stream().map(this::toVO).toList());
    }

    public List<ArchiveS2Dtos.ImportRowVO> rows(Long batchId, CurrentUser user) {
        ImportBatch batch = requireBatch(batchId);
        if (user.dataScope() != null && user.dataScope() != 1
                && (!batch.getOperatorId().equals(user.id()))) {
            throw new BizException(403, "无权查看他人导入批次");
        }
        return rowMapper.selectList(Wrappers.<ImportBatchRow>lambdaQuery()
                        .eq(ImportBatchRow::getBatchId, batchId)
                        .orderByAsc(ImportBatchRow::getRowNo))
                .stream().map(r -> new ArchiveS2Dtos.ImportRowVO(
                        r.getId(), r.getBatchId(), r.getRowNo(), r.getEmployeeNo(), r.getEmployeeName(),
                        r.getFieldName(), r.getErrorMsg(), r.getRawData()))
                .toList();
    }

    /** 员工 Excel 导入完成后写入批次与失败行，供导入导出中心追溯。 */
    @Transactional
    public Long recordEmployeeImport(String fileName,
                                     List<EmployeeExcelRow> rows,
                                     List<ImportResult.RowError> errors,
                                     CurrentUser user) {
        ImportBatch batch = new ImportBatch();
        batch.setBatchNo("IMP" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(10, 99));
        batch.setBizType("EMPLOYEE");
        batch.setFileName(fileName == null ? "员工档案导入.xlsx" : fileName);
        batch.setTotalRows(rows == null ? 0 : rows.size());
        batch.setSuccessRows((rows == null ? 0 : rows.size()) - (errors == null ? 0 : errors.size()));
        batch.setFailedRows(errors == null ? 0 : errors.size());
        batch.setStatus(errors == null || errors.isEmpty() ? 1 : (batch.getSuccessRows() > 0 ? 2 : 3));
        batch.setOperatorId(user.id());
        SysUser account = user.id() == null ? null : userMapper.selectById(user.id());
        batch.setOperatorName(account == null ? "系统" : account.getRealName());
        batch.setRemark("文件导入自动生成");
        batchMapper.insert(batch);

        if (errors != null && rows != null) {
            for (ImportResult.RowError error : errors) {
                ImportBatchRow row = new ImportBatchRow();
                row.setBatchId(batch.getId());
                row.setRowNo(error.row());
                int index = error.row() - 2;
                if (index >= 0 && index < rows.size()) {
                    EmployeeExcelRow source = rows.get(index);
                    row.setEmployeeNo(source.getEmployeeNo());
                    row.setEmployeeName(source.getName());
                    row.setRawData(joinSource(source));
                }
                row.setErrorMsg(error.message());
                rowMapper.insert(row);
            }
        }
        return batch.getId();
    }

    private String joinSource(EmployeeExcelRow source) {
        return String.join("|",
                nullSafe(source.getEmployeeNo()), nullSafe(source.getName()),
                nullSafe(source.getDeptName()), nullSafe(source.getPositionName()));
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private ImportBatch requireBatch(Long id) {
        ImportBatch batch = batchMapper.selectById(id);
        if (batch == null) {
            throw new BizException(404, "导入批次不存在");
        }
        return batch;
    }

    private ArchiveS2Dtos.ImportBatchVO toVO(ImportBatch b) {
        return new ArchiveS2Dtos.ImportBatchVO(
                b.getId(), b.getBatchNo(), b.getBizType(), b.getFileName(),
                b.getTotalRows(), b.getSuccessRows(), b.getFailedRows(), b.getStatus(),
                b.getOperatorId(), b.getOperatorName(), b.getRemark(), b.getCreateTime());
    }
}
