package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.dto.SkillDtos.CategoryNode;
import com.tp.archive.dto.SkillDtos.CategorySaveRequest;
import com.tp.archive.dto.SkillDtos.EmployeeSkillSaveRequest;
import com.tp.archive.dto.SkillDtos.EmployeeSkillVO;
import com.tp.archive.dto.SkillDtos.SkillItem;
import com.tp.archive.dto.SkillDtos.SkillSaveRequest;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.Skill;
import com.tp.archive.entity.SkillCategory;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.SkillCategoryMapper;
import com.tp.archive.mapper.SkillMapper;
import com.tp.common.BizException;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class SkillService {

    private final SkillCategoryMapper categoryMapper;
    private final SkillMapper skillMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final EmployeeService employeeService;

    public SkillService(SkillCategoryMapper categoryMapper,
                        SkillMapper skillMapper,
                        EmployeeSkillMapper employeeSkillMapper,
                        EmployeeService employeeService) {
        this.categoryMapper = categoryMapper;
        this.skillMapper = skillMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.employeeService = employeeService;
    }

    // ---------- 技能分类 ----------

    public List<CategoryNode> tree() {
        List<SkillCategory> categories = categoryMapper.selectList(
                Wrappers.<SkillCategory>lambdaQuery().orderByAsc(SkillCategory::getSortNo));
        List<Skill> skills = skillMapper.selectList(
                Wrappers.<Skill>lambdaQuery().orderByAsc(Skill::getId));
        Map<Long, List<Skill>> grouped = skills.stream().collect(Collectors.groupingBy(Skill::getCategoryId));

        return categories.stream()
                .map(c -> new CategoryNode(
                        c.getId(), c.getCategoryName(), c.getSortNo(),
                        grouped.getOrDefault(c.getId(), List.of()).stream()
                                .map(s -> new SkillItem(s.getId(), s.getSkillName(), s.getSkillDesc(), s.getIsCore()))
                                .toList()))
                .toList();
    }

    public Long createCategory(CategorySaveRequest req) {
        SkillCategory c = new SkillCategory();
        c.setParentId(0L);
        c.setCategoryName(req.categoryName().trim());
        c.setSortNo(req.sortNo() == null ? 0 : req.sortNo());
        categoryMapper.insert(c);
        return c.getId();
    }

    public void updateCategory(Long id, CategorySaveRequest req) {
        SkillCategory c = new SkillCategory();
        c.setId(id);
        c.setCategoryName(req.categoryName().trim());
        c.setSortNo(req.sortNo());
        categoryMapper.updateById(c);
    }

    @Transactional
    public void deleteCategory(Long id) {
        Long count = skillMapper.selectCount(Wrappers.<Skill>lambdaQuery().eq(Skill::getCategoryId, id));
        if (count != null && count > 0) {
            throw new BizException(2101, "该分类下还有 " + count + " 个技能，请先处理");
        }
        categoryMapper.deleteById(id);
    }

    // ---------- 技能 ----------

    public List<SkillItem> skills(Long categoryId) {
        var wrapper = Wrappers.<Skill>lambdaQuery().orderByAsc(Skill::getId);
        wrapper.eq(categoryId != null, Skill::getCategoryId, categoryId);
        return skillMapper.selectList(wrapper).stream()
                .map(s -> new SkillItem(s.getId(), s.getSkillName(), s.getSkillDesc(), s.getIsCore()))
                .toList();
    }

    public Long createSkill(SkillSaveRequest req) {
        if (skillMapper.selectCount(Wrappers.<Skill>lambdaQuery()
                .eq(Skill::getSkillName, req.skillName().trim())) > 0) {
            throw new BizException(2102, "技能名称已存在：" + req.skillName());
        }
        Skill s = new Skill();
        s.setCategoryId(req.categoryId());
        s.setSkillName(req.skillName().trim());
        s.setSkillDesc(req.skillDesc());
        s.setIsCore(req.isCore() == null ? 0 : req.isCore());
        skillMapper.insert(s);
        return s.getId();
    }

    public void updateSkill(Long id, SkillSaveRequest req) {
        Long duplicated = skillMapper.selectCount(Wrappers.<Skill>lambdaQuery()
                .eq(Skill::getSkillName, req.skillName().trim())
                .ne(Skill::getId, id));
        if (duplicated != null && duplicated > 0) {
            throw new BizException(2102, "技能名称已存在：" + req.skillName());
        }
        Skill s = new Skill();
        s.setId(id);
        s.setCategoryId(req.categoryId());
        s.setSkillName(req.skillName().trim());
        s.setSkillDesc(req.skillDesc());
        s.setIsCore(req.isCore());
        skillMapper.updateById(s);
    }

    @Transactional
    public void deleteSkill(Long id) {
        Long used = employeeSkillMapper.selectCount(
                Wrappers.<EmployeeSkill>lambdaQuery().eq(EmployeeSkill::getSkillId, id));
        if (used != null && used > 0) {
            throw new BizException(2103, "该技能已被 " + used + " 名员工使用，不能删除");
        }
        skillMapper.deletePhysically(id);
    }

    // ---------- 员工技能 ----------

    public List<EmployeeSkillVO> employeeSkills(Long employeeId, CurrentUser user) {
        employeeService.get(employeeId, user); // 复用数据范围校验
        List<EmployeeSkill> rows = employeeSkillMapper.selectList(
                Wrappers.<EmployeeSkill>lambdaQuery().eq(EmployeeSkill::getEmployeeId, employeeId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Skill> skillMap = skillMapper.selectBatchIds(
                        rows.stream().map(EmployeeSkill::getSkillId).distinct().toList())
                .stream().collect(Collectors.toMap(Skill::getId, s -> s));
        Map<Long, String> categoryNames = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(SkillCategory::getId, SkillCategory::getCategoryName));

        return rows.stream()
                .map(r -> {
                    Skill skill = skillMap.get(r.getSkillId());
                    String categoryName = skill == null ? "" : categoryNames.getOrDefault(skill.getCategoryId(), "");
                    return new EmployeeSkillVO(
                            r.getSkillId(),
                            skill == null ? "已删除技能" : skill.getSkillName(),
                            categoryName,
                            r.getSkillLevel(),
                            r.getMasteryMonths(),
                            r.getCertFlag(),
                            r.getLastUseDate());
                })
                .toList();
    }

    /** 全量覆盖：先物理删除该员工旧记录，再插入新记录（避免逻辑删除与唯一索引冲突）。 */
    @Transactional
    public void saveEmployeeSkills(Long employeeId, List<EmployeeSkillSaveRequest> items, CurrentUser user) {
        var employee = employeeService.get(employeeId, user);
        employeeSkillMapper.deleteByEmployeeId(employeeId);
        for (EmployeeSkillSaveRequest item : items) {
            EmployeeSkill es = new EmployeeSkill();
            es.setEmployeeId(employeeId);
            es.setDeptId(employee.deptId());
            es.setSkillId(item.skillId());
            es.setSkillLevel(item.skillLevel());
            es.setMasteryMonths(item.masteryMonths() == null ? 0 : item.masteryMonths());
            es.setCertFlag(item.certFlag() == null ? 0 : item.certFlag());
            employeeSkillMapper.insert(es);
        }
    }
}
