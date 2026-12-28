package com.tp.archive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.archive.entity.PerformanceRecord;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface PerformanceRecordMapper extends BaseMapper<PerformanceRecord> {

    /** 绩效支持重录同一 (员工, 年份, 周期)，物理删除避免唯一索引残留。 */
    @Delete("DELETE FROM performance_record WHERE id = #{id}")
    int deletePhysically(@Param("id") Long id);
}
