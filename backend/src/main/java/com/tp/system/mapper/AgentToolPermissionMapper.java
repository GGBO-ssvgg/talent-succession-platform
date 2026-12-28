package com.tp.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.system.entity.AgentToolPermission;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface AgentToolPermissionMapper extends BaseMapper<AgentToolPermission> {

    @Delete("DELETE FROM agent_tool_permission WHERE role_id = #{roleId}")
    int deleteByRoleId(@Param("roleId") Long roleId);
}
