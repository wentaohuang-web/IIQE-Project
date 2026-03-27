package com.ruoyi.system.service;

import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.Subject;

import java.util.List;

/**
 * 科目/章节管理 Service
 */
public interface ISubjectService {

    // ---- 科目 ----
    List<Subject> listSubjects(Long courseId);

    Subject getSubjectById(Long id);

    void saveSubject(Subject subject);

    void updateSubject(Subject subject);

    void deleteSubject(Long id);

    // ---- 章节 ----
    List<Chapter> listChapters(Long courseId, Long subjectId);

    Chapter getChapterById(Long id);

    void saveChapter(Chapter chapter);

    void updateChapter(Chapter chapter);

    void deleteChapter(Long id);
}
