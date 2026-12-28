package com.tp.system;

import cn.dev33.satoken.stp.StpUtil;
import com.tp.common.BizException;
import com.tp.system.entity.SysUser;
import com.tp.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    private final SysUserMapper userMapper;

    public CurrentUserService(SysUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public CurrentUser current() {
        if (!StpUtil.isLogin()) {
            throw new BizException(1401, "未登录或登录已过期");
        }
        long userId = StpUtil.getLoginIdAsLong();
        SysUser user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(1401, "账号不存在或已停用");
        }
        return new CurrentUser(
                user.getId(),
                user.getDeptId(),
                user.getDataScope(),
                user.getEmployeeId(),
                userMapper.selectRoleCodes(userId),
                userMapper.selectPermCodes(userId)
        );
    }
}
