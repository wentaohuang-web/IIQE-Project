package com.ruoyi.web.controller.system;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.Course;
import com.ruoyi.system.domain.Subject;
import com.ruoyi.system.service.ICourseService;
import com.ruoyi.system.service.ISubjectService;
import javax.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
public class CourseController {
    private final ICourseService courseService;
    private final ISubjectService subjectService;

    public CourseController(ICourseService courseService, ISubjectService subjectService) {
        this.courseService = courseService;
        this.subjectService = subjectService;
    }

    // ==================== 课程 ====================

    @GetMapping("/system/course/list")
    @PreAuthorize("@ss.hasPermi('iiqe:course:list')")
    public AjaxResult listCourses(@RequestParam(required = false) String keyword) {
        return AjaxResult.success(courseService.listCourses(keyword));
    }

    @PostMapping("/system/course")
    @PreAuthorize("@ss.hasPermi('iiqe:course:add')")
    public AjaxResult saveCourse(@Valid @RequestBody Course course) {
        courseService.saveCourse(course);
        return AjaxResult.success();
    }

    @PutMapping("/system/course/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:course:edit')")
    public AjaxResult updateCourse(@PathVariable Long id, @Valid @RequestBody Course course) {
        course.setId(id);
        courseService.updateCourse(course);
        return AjaxResult.success();
    }

    @DeleteMapping("/system/course/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:course:remove')")
    public AjaxResult deleteCourse(@PathVariable Long id) {
        courseService.deleteCourse(id);
        return AjaxResult.success();
    }

    // ==================== 科目 ====================

    @GetMapping("/system/subject/list")
    @PreAuthorize("@ss.hasPermi('iiqe:subject:list')")
    public AjaxResult listSubjects(@RequestParam(required = false) Long courseId) {
        return AjaxResult.success(subjectService.listSubjects(courseId));
    }

    @PostMapping("/system/subject")
    @PreAuthorize("@ss.hasPermi('iiqe:subject:add')")
    public AjaxResult saveSubject(@Valid @RequestBody Subject subject) {
        subjectService.saveSubject(subject);
        return AjaxResult.success();
    }

    @PutMapping("/system/subject/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:subject:edit')")
    public AjaxResult updateSubject(@PathVariable Long id, @Valid @RequestBody Subject subject) {
        subject.setId(id);
        subjectService.updateSubject(subject);
        return AjaxResult.success();
    }

    @DeleteMapping("/system/subject/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:subject:remove')")
    public AjaxResult deleteSubject(@PathVariable Long id) {
        subjectService.deleteSubject(id);
        return AjaxResult.success();
    }

    // ==================== 章节 ====================

    @GetMapping("/system/chapter/list")
    @PreAuthorize("@ss.hasPermi('iiqe:chapter:list')")
    public AjaxResult listChapters(@RequestParam(required = false) Long courseId, @RequestParam(required = false) Long subjectId) {
        return AjaxResult.success(subjectService.listChapters(courseId, subjectId));
    }

    @PostMapping("/system/chapter")
    @PreAuthorize("@ss.hasPermi('iiqe:chapter:add')")
    public AjaxResult saveChapter(@Valid @RequestBody Chapter chapter) {
        subjectService.saveChapter(chapter);
        return AjaxResult.success();
    }

    @PutMapping("/system/chapter/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:chapter:edit')")
    public AjaxResult updateChapter(@PathVariable Long id, @Valid @RequestBody Chapter chapter) {
        chapter.setId(id);
        subjectService.updateChapter(chapter);
        return AjaxResult.success();
    }

    @DeleteMapping("/system/chapter/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:chapter:remove')")
    public AjaxResult deleteChapter(@PathVariable Long id) {
        subjectService.deleteChapter(id);
        return AjaxResult.success();
    }
}
