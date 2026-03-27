package com.ruoyi.system.service;

import com.ruoyi.system.domain.Course;

import java.util.List;

/**
 * 课程管理 Service
 */
public interface ICourseService {

    List<Course> listCourses(String keyword);

    Course getCourseById(Long id);

    void saveCourse(Course course);

    void updateCourse(Course course);

    void deleteCourse(Long id);
}
