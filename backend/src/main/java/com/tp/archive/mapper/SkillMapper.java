package com.tp.archive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.archive.entity.Skill;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SkillMapper extends BaseMapper<Skill> {

    /** 未被使用的技能直接物理删除，避免 skill_name 唯一索引与逻辑删除冲突。 */
    @Delete("DELETE FROM skill WHERE id = #{id}")
    int deletePhysically(@Param("id") Long id);
}
