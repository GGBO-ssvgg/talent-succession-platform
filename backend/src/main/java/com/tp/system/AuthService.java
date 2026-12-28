package com.tp.system;

import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.common.BizException;
import com.tp.common.PasswordUtil;
import com.tp.system.dto.LoginRequest;
import com.tp.system.dto.LoginResult;
import com.tp.system.entity.SysUser;
import com.tp.system.mapper.SysUserMapper;
import com.tp.system.service.LoginLogService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {

    private final SysUserMapper userMapper;
    private final LoginLogService loginLogService;

    public AuthService(SysUserMapper userMapper, LoginLogService loginLogService) {
        this.userMapper = userMapper;
        this.loginLogService = loginLogService;
    }

    public LoginResult login(LoginRequest req) {
        SysUser user = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, req.username()));
        // 用户名不存在与密码错误返回同一提示，避免账号枚举
        if (user == null || user.getStatus() == null || user.getStatus() != 1
                || !PasswordUtil.matches(req.password(), user.getPassword())) {
            loginLogService.record(user == null ? null : user.getId(), req.username(),
                    user == null ? null : user.getDeptId(), false, "用户名或密码错误");
            throw new BizException(1402, "用户名或密码错误");
        }

        StpUtil.login(user.getId());
        SaTokenInfo token = StpUtil.getTokenInfo();
        loginLogService.record(user.getId(), user.getUsername(), user.getDeptId(), true, null);

        SysUser patch = new SysUser();
        patch.setId(user.getId());
        patch.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(patch);

        return new LoginResult(token.getTokenName(), token.getTokenValue(), toProfile(user));
    }

    public Map<String, Object> currentUser() {
        long userId = StpUtil.getLoginIdAsLong();
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(1402, "用户不存在或已停用");
        }
        return toProfile(user);
    }

    private Map<String, Object> toProfile(SysUser user) {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("id", user.getId());
        profile.put("username", user.getUsername());
        profile.put("realName", user.getRealName());
        profile.put("employeeId", user.getEmployeeId());
        profile.put("deptId", user.getDeptId());
        profile.put("dataScope", user.getDataScope());

        List<String> roles = userMapper.selectRoleCodes(user.getId());
        List<String> perms = userMapper.selectPermCodes(user.getId());
        profile.put("roles", roles);
        profile.put("permissions", perms);
        return profile;
    }
}
