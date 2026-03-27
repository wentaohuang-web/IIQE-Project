package com.ruoyi.system.service.impl;

import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.Subject;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.SubjectMapper;
import com.ruoyi.system.service.ISubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SubjectServiceImpl implements ISubjectService {

    private final SubjectMapper subjectMapper;
    private final ChapterMapper chapterMapper;

    // ---- 科目 ----

    @Override
    public List<Subject> listSubjects(Long courseId) {
        return subjectMapper.selectSubjectList(courseId);
    }

    @Override
    public Subject getSubjectById(Long id) {
        return subjectMapper.selectSubjectById(id);
    }

    @Override
    public void saveSubject(Subject subject) {
        subjectMapper.insertSubject(subject);
    }

    @Override
    public void updateSubject(Subject subject) {
        subjectMapper.updateSubject(subject);
    }

    @Override
    public void deleteSubject(Long id) {
        subjectMapper.deleteSubjectById(id);
    }

    // ---- 章节 ----

    @Override
    public List<Chapter> listChapters(Long courseId, Long subjectId) {
        return chapterMapper.selectChapterList(courseId, subjectId);
    }

    @Override
    public Chapter getChapterById(Long id) {
        return chapterMapper.selectChapterById(id);
    }

    @Override
    public void saveChapter(Chapter chapter) {
        chapterMapper.insertChapter(chapter);
    }

    @Override
    public void updateChapter(Chapter chapter) {
        chapterMapper.updateChapter(chapter);
    }

    @Override
    public void deleteChapter(Long id) {
        chapterMapper.deleteChapterById(id);
    }
}
