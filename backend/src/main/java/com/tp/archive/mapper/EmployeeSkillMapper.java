package com.tp.archive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tp.archive.entity.EmployeeSkill;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface EmployeeSkillMapper extends BaseMapper<EmployeeSkill> {

    /** 员工技能是关联数据，整组替换时物理删除，避免逻辑删除与唯一索引冲突。 */
    @Delete("DELETE FROM employee_skill WHERE employee_id = #{employeeId}")
    int deleteByEmployeeId(@Param("employeeId") Long employeeId);
}
