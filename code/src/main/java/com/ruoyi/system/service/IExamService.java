package com.ruoyi.system.service;

import com.ruoyi.system.domain.ExamRecord;
import com.ruoyi.system.domain.dto.ExamSubmitDTO;
import com.ruoyi.system.domain.vo.ExamResultVO;
import com.ruoyi.system.domain.vo.QuestionVO;

import java.util.List;

/**
 * C端模考服务接口
 * design.md §2.6: 全真模考与数据回流
 */
public interface IExamService {

    /**
     * 生成模考卷 (按科目考纲权重抽题)
     */
    List<QuestionVO> generateMockExam(Long userId, Long subjectId);

    /**
     * 提交模考结果
     */
    ExamResultVO submitExam(Long userId, ExamSubmitDTO dto);

    /**
     * 查询用户模考历史
     */
    List<ExamRecord> getExamHistory(Long userId, Long subjectId);

    /**
     * 查询模考详情 (试卷溯源)
     */
    ExamRecord getExamDetail(Long examId);

    /**
     * 考试重置/二战 (design.md §3.5)
     * 清除该科目所有做题记录、模考记录，重置预测分
     */
    void resetExam(Long userId, Long subjectId);

    /**
     * 预热模考存根
     */
    void preheatMockStubs();
}
