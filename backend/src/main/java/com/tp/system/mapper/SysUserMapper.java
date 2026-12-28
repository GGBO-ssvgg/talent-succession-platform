package com.tp.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.system.entity.SysUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysUserMapper extends BaseMapper<SysUser> {

    @Select("""
            SELECT p.perm_code
              FROM sys_permission p
              JOIN sys_role_permission rp ON rp.permission_id = p.id
              JOIN sys_user_role ur ON ur.role_id = rp.role_id
             WHERE ur.user_id = #{userId} AND p.deleted = 0
            """)
    List<String> selectPermCodes(@Param("userId") Long userId);

    @Select("""
            SELECT r.role_code
              FROM sys_role r
              JOIN sys_user_role ur ON ur.role_id = r.id
             WHERE ur.user_id = #{userId} AND r.deleted = 0
            """)
    List<String> selectRoleCodes(@Param("userId") Long userId);
}
