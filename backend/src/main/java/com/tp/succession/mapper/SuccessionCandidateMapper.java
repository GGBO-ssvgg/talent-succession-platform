package com.tp.succession.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.succession.entity.SuccessionCandidate;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SuccessionCandidateMapper extends BaseMapper<SuccessionCandidate> {

    /** 重新生成候选池时整组物理删除，避免逻辑删除与唯一索引冲突。 */
    @Delete("DELETE FROM succession_candidate WHERE key_position_id = #{keyPositionId}")
    int deleteByKeyPosition(@Param("keyPositionId") Long keyPositionId);
}
