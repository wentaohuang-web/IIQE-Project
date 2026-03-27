package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.Chapter;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 章节 Mapper
 */
@Mapper
public interface ChapterMapper {

    List<Chapter> selectChapterList(@Param("courseId") Long courseId, @Param("subjectId") Long subjectId);

    /** 按科目查章节 (C端便捷方法, courseId=null) */
    default List<Chapter> selectChapterList(Long subjectId) {
        return selectChapterList(null, subjectId);
    }

    Chapter selectChapterById(@Param("id") Long id);

    int insertChapter(Chapter chapter);

    int updateChapter(Chapter chapter);

    int deleteChapterById(@Param("id") Long id);
}
