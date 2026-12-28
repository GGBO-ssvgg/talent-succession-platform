package com.tp.archive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.archive.entity.PerformanceDimRecord;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface PerformanceDimRecordMapper extends BaseMapper<PerformanceDimRecord> {

    @Delete("DELETE FROM performance_dim_record WHERE record_id = #{recordId}")
    int deleteByRecordId(@Param("recordId") Long recordId);
}
