package com.tp.common;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.tp.system.CurrentUser;

/**
 * 行级数据范围注入（3 档）。
 *
 * 用法约定：所有列表/分页/详情查询在构造完业务条件后调用一次，
 * 不要另写"全量查询"绕过；跨部门场景需显式说明并写审计日志。
 *
 * @param deptColumn  表上的部门字段（如 Employee::getDeptId）
 * @param ownerColumn 归属人字段（如 Employee::getId）；部门表本身传主键
 */
public final class ScopeHelper {

    private ScopeHelper() {
    }

    public static <T> void apply(LambdaQueryWrapper<T> wrapper,
                                 SFunction<T, ?> deptColumn,
                                 SFunction<T, ?> ownerColumn,
                                 CurrentUser user) {
        Integer scope = user.dataScope();
        if (scope == null || scope == 1) {
            return;
        }
        if (scope == 2) {
            wrapper.eq(deptColumn, user.deptId());
            return;
        }
        // 仅本人：未绑定员工则无可见数据
        if (user.employeeId() == null) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.eq(ownerColumn, user.employeeId());
    }
}
