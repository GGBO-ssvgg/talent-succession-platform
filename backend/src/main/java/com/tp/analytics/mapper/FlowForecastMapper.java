package com.tp.analytics.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.analytics.entity.FlowForecast;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface FlowForecastMapper extends BaseMapper<FlowForecast> {

    /**
     * 重算前清理该部门的全部历史预测。
     *
     * 不能按 calc_date 删：唯一索引是 (dept_id, metric_code, forecast_period)，不含 calc_date，
     * 昨天算出的记录会一直占用 (0, INFLOW, 2027) 这类槽位，导致今天重算直接唯一键冲突。
     */
    @Delete("DELETE FROM flow_forecast WHERE dept_id = #{deptId}")
    int deleteByDept(@Param("deptId") Long deptId);
}
