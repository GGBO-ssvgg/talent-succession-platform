package com.tp.archive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.archive.entity.Employee;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface EmployeeMapper extends BaseMapper<Employee> {

    /**
     * 统计工号占用情况，包含已逻辑删除的记录。
     * 唯一索引不区分 deleted，因此校验必须绕过逻辑删除过滤，否则会抛 Duplicate entry。
     */
    @Select("SELECT COUNT(1) FROM employee WHERE employee_no = #{no} AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    int countByNoIncludingDeleted(@Param("no") String no, @Param("excludeId") Long excludeId);

    @Select("SELECT employee_no FROM employee")
    List<String> selectAllNosIncludingDeleted();
}
