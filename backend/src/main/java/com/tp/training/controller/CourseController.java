package com.tp.training.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.training.dto.TrainingDtos.CategorySaveRequest;
import com.tp.training.dto.TrainingDtos.CategoryVO;
import com.tp.training.dto.TrainingDtos.CourseSaveRequest;
import com.tp.training.dto.TrainingDtos.CourseVO;
import com.tp.training.service.CourseService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/training")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @GetMapping("/course-categories")
    @SaCheckPermission("course:list")
    public R<List<CategoryVO>> categories() {
        return R.ok(courseService.categories());
    }

    @PostMapping("/course-categories")
    @SaCheckPermission("course:manage")
    public R<Long> createCategory(@Valid @RequestBody CategorySaveRequest req) {
        return R.ok(courseService.saveCategory(null, req));
    }

    @PutMapping("/course-categories/{id}")
    @SaCheckPermission("course:manage")
    public R<Long> updateCategory(@PathVariable Long id, @Valid @RequestBody CategorySaveRequest req) {
        return R.ok(courseService.saveCategory(id, req));
    }

    @DeleteMapping("/course-categories/{id}")
    @SaCheckPermission("course:manage")
    public R<Void> deleteCategory(@PathVariable Long id) {
        courseService.deleteCategory(id);
        return R.ok();
    }

    @GetMapping("/courses")
    @SaCheckPermission("course:list")
    public R<List<CourseVO>> courses(@RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) Long categoryId) {
        return R.ok(courseService.courses(keyword, categoryId));
    }

    @PostMapping("/courses")
    @SaCheckPermission("course:manage")
    public R<Long> createCourse(@Valid @RequestBody CourseSaveRequest req) {
        return R.ok(courseService.saveCourse(null, req));
    }

    @PutMapping("/courses/{id}")
    @SaCheckPermission("course:manage")
    public R<Long> updateCourse(@PathVariable Long id, @Valid @RequestBody CourseSaveRequest req) {
        return R.ok(courseService.saveCourse(id, req));
    }

    @DeleteMapping("/courses/{id}")
    @SaCheckPermission("course:manage")
    public R<Void> deleteCourse(@PathVariable Long id) {
        courseService.deleteCourse(id);
        return R.ok();
    }
}
