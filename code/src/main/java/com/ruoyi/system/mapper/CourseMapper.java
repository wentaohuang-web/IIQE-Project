package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.Course;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 课程 Mapper
 */
@Mapper
public interface CourseMapper {

    List<Course> selectCourseList(@Param("keyword") String keyword);

    Course selectCourseById(@Param("id") Long id);

    int insertCourse(Course course);

    int updateCourse(Course course);

    int deleteCourseById(@Param("id") Long id);
}
