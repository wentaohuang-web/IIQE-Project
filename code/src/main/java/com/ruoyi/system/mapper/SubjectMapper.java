package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.Subject;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 科目 Mapper
 */
@Mapper
public interface SubjectMapper {

    List<Subject> selectSubjectList(@Param("courseId") Long courseId);

    Subject selectSubjectById(@Param("id") Long id);

    /** 根据科目编码查询 (如 'p1', 'p2' 等前端 subjectCode) */
    Subject selectSubjectByCode(@Param("code") String code);

    int insertSubject(Subject subject);

    int updateSubject(Subject subject);

    int deleteSubjectById(@Param("id") Long id);
}
