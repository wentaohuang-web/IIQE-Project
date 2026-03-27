package com.ruoyi.system.service;

import com.ruoyi.system.domain.dto.AnswerSubmitDTO;
import com.ruoyi.system.domain.dto.QuestionBatchDTO;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.domain.vo.StudySubmitVO;

import java.util.List;
import java.util.Map;

/**
 * C端学习服务接口
 * design.md §2.1 间隔重复 + §2.2 智能Scope + §3.2 刷题闭环
 */
public interface IStudyService {

    /**
     * 获取混合组卷 (复习+新题)
     * design.md §3.2.1: 10道复习危重题 + 5道加权新题 + 其他填充
     */
    List<QuestionVO> fetchBatch(Long userId, QuestionBatchDTO dto);

    /**
     * 提交答题结果 (间隔重复算法核心入口)
     * design.md §2.1 + §6.2
     */
    StudySubmitVO submitAnswer(Long userId, Long subjectId, AnswerSubmitDTO dto);

    /**
     * 撤销秒懂 (后悔药)
     * design.md §3.2.4
     */
    void undoMastered(Long userId, Long questionId);

    /**
     * 题库浏览器 (design.md §2.7)
     * @param status mastered | learning | new | null(全部)
     */
    Map<String, Object> browseQuestions(Long userId, Long subjectId, Long chapterId,
                                         Integer difficulty, String status, int page, int pageSize);

    /**
     * 根据题目ID列表获取题目详情
     * @param userId 登录用户 ID
     * @param questionIds 要查询的题目ID列表
     * @return 题目详情列表
     */
    List<Map<String, Object>> getQuestionsByIds(Long userId, List<Long> questionIds);

    /**
     * B-P1-7: 学习仪表盘业务逻辑 (从 Controller 下沉到 Service)
     * design.md §6.5: Controller 只处理协议适配
     */
    Map<String, Object> getDashboardData(Long userId, Long subjectId);
}
