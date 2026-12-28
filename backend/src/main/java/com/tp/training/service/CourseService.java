package com.tp.training.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.Skill;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.SkillMapper;
import com.tp.common.BizException;
import com.tp.training.dto.TrainingDtos.CategorySaveRequest;
import com.tp.training.dto.TrainingDtos.CategoryVO;
import com.tp.training.dto.TrainingDtos.CourseSaveRequest;
import com.tp.training.dto.TrainingDtos.CourseVO;
import com.tp.training.entity.Course;
import com.tp.training.entity.CourseCategory;
import com.tp.training.entity.LearningPathNode;
import com.tp.training.mapper.CourseCategoryMapper;
import com.tp.training.mapper.CourseMapper;
import com.tp.training.mapper.LearningPathNodeMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CourseService {

    private final CourseMapper courseMapper;
    private final CourseCategoryMapper categoryMapper;
    private final LearningPathNodeMapper nodeMapper;
    private final PositionMapper positionMapper;
    private final SkillMapper skillMapper;

    public CourseService(CourseMapper courseMapper,
                         CourseCategoryMapper categoryMapper,
                         LearningPathNodeMapper nodeMapper,
                         PositionMapper positionMapper,
                         SkillMapper skillMapper) {
        this.courseMapper = courseMapper;
        this.categoryMapper = categoryMapper;
        this.nodeMapper = nodeMapper;
        this.positionMapper = positionMapper;
        this.skillMapper = skillMapper;
    }

    public List<CategoryVO> categories() {
        List<CourseCategory> categories = categoryMapper.selectList(
                Wrappers.<CourseCategory>lambdaQuery().orderByAsc(CourseCategory::getSortNo));
        Map<Long, Long> counts = courseMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(Course::getCategoryId, Collectors.counting()));
        return categories.stream()
                .map(c -> new CategoryVO(c.getId(), c.getCategoryName(), c.getSortNo(),
                        counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional
    public Long saveCategory(Long id, CategorySaveRequest req) {
        CourseCategory category = id == null ? new CourseCategory() : categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException(2601, "课程分类不存在");
        }
        category.setCategoryName(req.categoryName().trim());
        category.setSortNo(req.sortNo() == null ? 0 : req.sortNo());
        if (id == null) {
            category.setParentId(0L);
            categoryMapper.insert(category);
        } else {
            categoryMapper.updateById(category);
        }
        return category.getId();
    }

    @Transactional
    public void deleteCategory(Long id) {
        Long count = courseMapper.selectCount(Wrappers.<Course>lambdaQuery().eq(Course::getCategoryId, id));
        if (count != null && count > 0) {
            throw new BizException(2602, "该分类下还有 " + count + " 门课程");
        }
        categoryMapper.deleteById(id);
    }

    public List<CourseVO> courses(String keyword, Long categoryId) {
        var wrapper = Wrappers.<Course>lambdaQuery().orderByAsc(Course::getId);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(Course::getCourseName, keyword.trim());
        }
        wrapper.eq(categoryId != null, Course::getCategoryId, categoryId);

        List<Course> courses = courseMapper.selectList(wrapper);
        if (courses.isEmpty()) {
            return List.of();
        }
        Map<Long, String> categoryNames = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(CourseCategory::getId, CourseCategory::getCategoryName));
        Map<Long, String> skillNames = skillMapper.selectList(null).stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getSkillName));
        Map<Long, String> positionNames = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName));

        return courses.stream().map(c -> {
            Long skillId = firstId(c.getSkillIds());
            Long positionId = firstId(c.getApplicablePos());
            return new CourseVO(c.getId(), c.getCategoryId(),
                    categoryNames.getOrDefault(c.getCategoryId(), ""),
                    c.getCourseName(), c.getCourseType(),
                    skillId == null ? "" : skillNames.getOrDefault(skillId, ""),
                    positionId,
                    positionId == null ? "" : positionNames.getOrDefault(positionId, ""),
                    c.getDifficulty(), c.getDurationHours(), c.getProvider(), c.getOutline(), c.getStatus());
        }).toList();
    }

    @Transactional
    public Long saveCourse(Long id, CourseSaveRequest req) {
        Course course = id == null ? new Course() : courseMapper.selectById(id);
        if (course == null) {
            throw new BizException(2603, "课程不存在");
        }
        course.setCategoryId(req.categoryId());
        course.setCourseName(req.courseName().trim());
        course.setCourseType(req.courseType() == null ? "ONLINE" : req.courseType());
        course.setSkillIds(req.skillId() == null ? null : String.valueOf(req.skillId()));
        course.setApplicablePos(req.applicablePositionId() == null ? null : String.valueOf(req.applicablePositionId()));
        course.setDifficulty(req.difficulty() == null ? 2 : req.difficulty());
        course.setDurationHours(req.durationHours());
        course.setProvider(req.provider());
        course.setOutline(req.outline());
        course.setStatus(req.status() == null ? 1 : req.status());
        if (id == null) {
            courseMapper.insert(course);
        } else {
            courseMapper.updateById(course);
        }
        return course.getId();
    }

    @Transactional
    public void deleteCourse(Long id) {
        Long used = nodeMapper.selectCount(Wrappers.<LearningPathNode>lambdaQuery()
                .eq(LearningPathNode::getCourseId, id));
        if (used != null && used > 0) {
            throw new BizException(2604, "该课程已被 " + used + " 个学习路径引用");
        }
        courseMapper.deleteById(id);
    }

    private Long firstId(String csv) {
        if (!StringUtils.hasText(csv)) {
            return null;
        }
        String first = csv.split(",")[0].trim();
        try {
            return Long.valueOf(first);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
