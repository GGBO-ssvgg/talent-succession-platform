package com.tp.common;

import cn.dev33.satoken.stp.StpInterface;
import com.tp.system.mapper.SysUserMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/** Sa-Token 权限/角色来源：数据库，不在注解里硬编码。 */
@Component
public class StpInterfaceImpl implements StpInterface {

    private final SysUserMapper userMapper;

    public StpInterfaceImpl(SysUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return userMapper.selectPermCodes(Long.valueOf(loginId.toString()));
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return userMapper.selectRoleCodes(Long.valueOf(loginId.toString()));
    }
}
