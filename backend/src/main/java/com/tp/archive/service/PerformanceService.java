package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.dto.PerformanceDtos.DimScoreVO;
import com.tp.archive.dto.PerformanceDtos.DimensionVO;
import com.tp.archive.dto.PerformanceDtos.RecordVO;
import com.tp.archive.dto.PerformanceDtos.SaveRequest;
import com.tp.archive.entity.PerformanceDimRecord;
import com.tp.archive.entity.PerformanceDimension;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.mapper.PerformanceDimRecordMapper;
import com.tp.archive.mapper.PerformanceDimensionMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.common.BizException;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class PerformanceService {

    private final PerformanceRecordMapper recordMapper;
    private final PerformanceDimRecordMapper dimRecordMapper;
    private final PerformanceDimensionMapper dimensionMapper;
    private final EmployeeService employeeService;

    public PerformanceService(PerformanceRecordMapper recordMapper,
                              PerformanceDimRecordMapper dimRecordMapper,
                              PerformanceDimensionMapper dimensionMapper,
                              EmployeeService employeeService) {
        this.recordMapper = recordMapper;
        this.dimRecordMapper = dimRecordMapper;
        this.dimensionMapper = dimensionMapper;
        this.employeeService = employeeService;
    }

    public List<DimensionVO> dimensions() {
        return dimensionMapper.selectList(Wrappers.<PerformanceDimension>lambdaQuery()
                        .orderByAsc(PerformanceDimension::getSortNo))
                .stream()
                .map(d -> new DimensionVO(d.getId(), d.getDimCode(), d.getDimName(), d.getWeight()))
                .toList();
    }

    public List<RecordVO> listByEmployee(Long employeeId, CurrentUser user) {
        employeeService.get(employeeId, user); // 数据范围校验

        List<PerformanceRecord> records = recordMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
                        .eq(PerformanceRecord::getEmployeeId, employeeId)
                        .orderByDesc(PerformanceRecord::getPerfYear)
                        .orderByDesc(PerformanceRecord::getId));
        if (records.isEmpty()) {
            return List.of();
        }

        Map<Long, PerformanceDimension> dimMap = dimensionMapper.selectList(null).stream()
                .collect(Collectors.toMap(PerformanceDimension::getId, d -> d));
        Map<Long, List<PerformanceDimRecord>> dimRecords = dimRecordMapper.selectList(
                        Wrappers.<PerformanceDimRecord>lambdaQuery()
                                .in(PerformanceDimRecord::getRecordId,
                                        records.stream().map(PerformanceRecord::getId).toList()))
                .stream().collect(Collectors.groupingBy(PerformanceDimRecord::getRecordId));

        return records.stream().map(r -> new RecordVO(
                r.getId(), r.getPerfYear(), r.getPerfPeriod(), r.getScore(), r.getRating(),
                r.getRankInDept(), r.getComment(),
                dimRecords.getOrDefault(r.getId(), Collections.emptyList()).stream()
                        .map(dr -> {
                            PerformanceDimension d = dimMap.get(dr.getDimensionId());
                            return new DimScoreVO(dr.getDimensionId(),
                                    d == null ? "已删除维度" : d.getDimName(),
                                    d == null ? null : d.getWeight(),
                                    dr.getScore());
                        })
                        .toList()
        )).toList();
    }

    @Transactional
    public Long save(Long employeeId, SaveRequest req, CurrentUser user) {
        var employee = employeeService.get(employeeId, user);
        String period = req.perfPeriod() == null || req.perfPeriod().isBlank() ? "YEAR" : req.perfPeriod();

        PerformanceRecord record = recordMapper.selectOne(Wrappers.<PerformanceRecord>lambdaQuery()
                .eq(PerformanceRecord::getEmployeeId, employeeId)
                .eq(PerformanceRecord::getPerfYear, req.perfYear())
                .eq(PerformanceRecord::getPerfPeriod, period));

        if (record == null) {
            record = new PerformanceRecord();
            record.setEmployeeId(employeeId);
            record.setDeptId(employee.deptId());
            record.setPerfYear(req.perfYear());
            record.setPerfPeriod(period);
            applyFields(record, req);
            recordMapper.insert(record);
        } else {
            applyFields(record, req);
            recordMapper.updateById(record);
            dimRecordMapper.deleteByRecordId(record.getId());
        }

        if (req.dims() != null) {
            for (var dim : req.dims()) {
                if (dim.score() == null) {
                    continue;
                }
                PerformanceDimRecord dr = new PerformanceDimRecord();
                dr.setRecordId(record.getId());
                dr.setDimensionId(dim.dimensionId());
                dr.setScore(dim.score());
                dimRecordMapper.insert(dr);
            }
        }
        return record.getId();
    }

    @Transactional
    public void delete(Long recordId, CurrentUser user) {
        PerformanceRecord record = recordMapper.selectById(recordId);
        if (record == null) {
            throw new BizException(2201, "绩效记录不存在");
        }
        employeeService.get(record.getEmployeeId(), user); // 越权校验
        dimRecordMapper.deleteByRecordId(recordId);
        recordMapper.deletePhysically(recordId);
    }

    private void applyFields(PerformanceRecord record, SaveRequest req) {
        record.setScore(req.score());
        record.setRating(req.rating());
        record.setComment(req.comment());
    }
}
