package com.tp.succession.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.succession.entity.SuccessionCandidateLog;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SuccessionCandidateLogMapper extends BaseMapper<SuccessionCandidateLog> {

    /** 关键岗位被移除时，候选池与流转流水一起清理，避免留下孤儿记录。 */
    @Delete("DELETE FROM succession_candidate_log WHERE key_position_id = #{keyPositionId}")
    int deleteByKeyPosition(@Param("keyPositionId") Long keyPositionId);
}
