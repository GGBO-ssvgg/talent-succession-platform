package com.tp.promotion.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.promotion.entity.PromotionCandidate;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface PromotionCandidateMapper extends BaseMapper<PromotionCandidate> {

    /** 重新筛选时整组物理删除，避免逻辑删除与唯一索引冲突。 */
    @Delete("DELETE FROM promotion_candidate WHERE plan_id = #{planId}")
    int deleteByPlan(@Param("planId") Long planId);
}
