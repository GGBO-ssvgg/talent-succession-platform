package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.system.CurrentUser;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 组织数据（部门/岗位）查询。部门与岗位不是"个人数据"，
 * 数据范围 2/3 统一按"本部门"收敛，避免下拉框泄露他部门岗位。
 *
 * 两个查询结果按「数据范围 + 部门」缓存到 Redis（TTL 5 分钟）：
 * 员工档案页每打开一次就要拉一遍部门与岗位，而它们几乎不变。
 */
@Service
public class OrgService {

    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;

    public OrgService(DepartmentMapper departmentMapper, PositionMapper positionMapper) {
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
    }

    // key 必须带 dataScope：范围 1 看到全公司，范围 2/3 只看到本部门，混用会串数据
    @Cacheable(cacheNames = "org:departments",
            key = "(#user.dataScope() ?: -1) + ':' + (#user.deptId() ?: -1)")
    public List<Department> departments(CurrentUser user) {
        var wrapper = Wrappers.<Department>lambdaQuery()
                .eq(Department::getStatus, 1)
                .orderByAsc(Department::getSortNo);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(Department::getId, user.deptId());
        }
        return departmentMapper.selectList(wrapper);
    }

    @Cacheable(cacheNames = "org:positions",
            key = "(#user.dataScope() ?: -1) + ':' + (#user.deptId() ?: -1) + ':' + (#deptId ?: 'all')")
    public List<Position> positions(Long deptId, CurrentUser user) {
        var wrapper = Wrappers.<Position>lambdaQuery()
                .eq(Position::getStatus, 1)
                .orderByAsc(Position::getId);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(Position::getDeptId, user.deptId());
        } else if (deptId != null) {
            wrapper.eq(Position::getDeptId, deptId);
        }
        return positionMapper.selectList(wrapper);
    }
}
