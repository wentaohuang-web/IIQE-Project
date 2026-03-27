package com.ruoyi.system.service;

import com.ruoyi.system.domain.Question;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 题目管理 Service
 */
public interface IQuestionService {

    List<Question> listQuestions(Long subjectId, Integer difficulty, Integer status, String keyword);

    Question getQuestionById(Long id);

    void saveQuestion(Question question);

    void updateQuestion(Question question);

    void deleteQuestion(Long id);

    /**
     * 按 design.md §2.4 阈值重算全库题目难度
     * <15% → 0(简单), 15-40% → 1(普通), 40-70% → 2(困难), ≥70% → 3(地狱)
     * 冷启动保护: stats_attempts < 10 锁定为1
     */
    String recalculateDifficulty();

    /**
     * 导入题目(Excel)
     */
    String importQuestions(MultipartFile file, Long courseId, Long subjectId,
                           Long defaultChapterId, String conflictPolicy);

    /**
     * 导出题目为 CSV
     */
    String exportQuestionsCsv(Long subjectId, Integer difficulty, Integer status, String keyword);
}
