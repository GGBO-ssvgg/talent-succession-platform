package com.tp.succession.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.succession.entity.PositionCompetency;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface PositionCompetencyMapper extends BaseMapper<PositionCompetency> {

    /**
     * 物理删除某岗位的胜任力配置。
     *
     * <p>表上 uk_pos_skill(position_id, skill_id) 不包含 deleted 列，逻辑删除会留下 deleted=1 的
     * 占位行继续占用唯一键，导致「先删后插」的保存流程第二次必然 1500 唯一键冲突，
     * 因此这里必须物理删除。
     */
    @Delete("DELETE FROM position_competency WHERE position_id = #{positionId}")
    int deleteByPosition(@Param("positionId") Long positionId);
}
