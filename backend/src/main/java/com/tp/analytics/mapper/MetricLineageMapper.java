package com.tp.analytics.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.analytics.entity.MetricLineage;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface MetricLineageMapper extends BaseMapper<MetricLineage> {

    /** 血缘整链重存：物理删除后重建，避免逻辑删除残留旧行。 */
    @Delete("DELETE FROM metric_lineage WHERE metric_id = #{metricId}")
    int deleteByMetricId(@Param("metricId") Long metricId);
}
