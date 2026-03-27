package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.ExamRecord;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.ExamRecordMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * P0-4: C端诊断报告接口
 * 前端 report.js 调用 GET /api/report/diagnostic
 * design.md §4.1: 五维度诊断可视化 — 聚合章节正确率、模考曲线、预测分、薄弱点
 */
@RestController
@RequestMapping("/api/report")
@RequiredArgsConstructor
public class ReportController {

    private final UserRecordMapper userRecordMapper;
    private final ExamRecordMapper examRecordMapper;
    private final UserLearningMapper userLearningMapper;
    private final com.ruoyi.system.mapper.SubjectMapper subjectMapper;

    /**
     * 综合诊断报告
     * 聚合以下维度:
     * 1. 学习概况 (预测分、进度、考试日期)
     * 2. 各章节正确率 (雷达图数据)
     * 3. 薄弱章节列表 (正确率 < 60%)
     * 4. 模考历史 (趋势曲线)
     * 5. 池状态 (新题/学习中/已掌握)
     */
    @GetMapping("/diagnostic")
    public AjaxResult diagnostic(@RequestParam(required = false) Long subjectId,
                                  @RequestParam(required = false) Long courseId,
                                  @RequestParam(required = false) String subjectCode,
                                  @RequestParam(required = false) Long userId,
                                  @RequestParam(required = false) Long targetUserId) {
        Long effectiveUserId = targetUserId != null ? targetUserId : (userId != null ? userId : SecurityUtils.getUserId());
        // 前端 report.js 传 subjectCode (如 'p1'), 后端需要解析为 subjectId
        // 优先级: subjectId > courseId > subjectCode 查询
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        if (effectiveSubjectId == null && subjectCode != null && !subjectCode.isEmpty()) {
            // 通过 subjectCode 反查 subjectId
            com.ruoyi.system.domain.Subject subject = subjectMapper.selectSubjectByCode(subjectCode);
            if (subject != null) {
                effectiveSubjectId = subject.getId();
            }
        }
        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "subjectId / courseId / subjectCode 至少传一个");
        }
        Map<String, Object> report = new HashMap<>();

        // 1. 学习概况
        UserLearning learning = userLearningMapper.selectByUserAndSubject(effectiveUserId, effectiveSubjectId);
        Map<String, Object> overview = new HashMap<>();
        if (learning != null) {
            overview.put("predictedScore", learning.getPredictedScore());
            overview.put("predictedStatus", learning.getPredictedStatus());
            overview.put("progressRate", learning.getProgressRate());
            overview.put("bestMockScore", learning.getBestMockScore());
            overview.put("examDate", learning.getExamDate());
        }
        report.put("overview", overview);

        // 2. 各章节正确率 (雷达图)
        List<Map<String, Object>> chapterStats = userRecordMapper.selectChapterStats(effectiveUserId, effectiveSubjectId);
        for (Map<String, Object> stat : chapterStats) {
            int total = ((Number) stat.getOrDefault("totalQuestions", 0)).intValue();
            int passed = ((Number) stat.getOrDefault("passedCount", 0)).intValue();
            stat.put("correctRate", total > 0 ? Math.round(passed * 1000.0 / total) / 10.0 : 0);
        }
        report.put("chapterStats", chapterStats);

        // 3. 薄弱章节
        List<Map<String, Object>> weakPoints = new ArrayList<>();
        for (Map<String, Object> stat : chapterStats) {
            double rate = ((Number) stat.getOrDefault("correctRate", 0)).doubleValue();
            if (rate < 60.0) {
                weakPoints.add(stat);
            }
        }
        report.put("weakPoints", weakPoints);

        // 4. 模考历史 (趋势曲线)
        List<ExamRecord> examHistory = examRecordMapper.selectByUser(effectiveUserId, effectiveSubjectId);
        List<Map<String, Object>> examTrend = new ArrayList<>();
        for (ExamRecord exam : examHistory) {
            Map<String, Object> point = new HashMap<>();
            point.put("examId", exam.getId());
            point.put("score", exam.getScore());
            point.put("totalQuestions", exam.getTotalQuestions());
            point.put("correctCount", exam.getCorrectCount());
            point.put("durationSeconds", exam.getDurationSeconds());
            point.put("createTime", exam.getCreateTime());
            examTrend.add(point);
        }
        report.put("examHistory", examTrend);

        // 5. 池状态
        List<Long> masteredIds = userRecordMapper.selectMasteredQuestionIds(effectiveUserId, effectiveSubjectId);
        List<Long> learningIds = userRecordMapper.selectLearningQuestionIds(effectiveUserId, effectiveSubjectId);
        List<Long> doneIds = userRecordMapper.selectDoneQuestionIds(effectiveUserId, effectiveSubjectId);
        Map<String, Object> poolStatus = new HashMap<>();
        poolStatus.put("masteredCount", masteredIds.size());
        poolStatus.put("learningCount", learningIds.size());
        poolStatus.put("doneCount", doneIds.size());
        report.put("poolStatus", poolStatus);

        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);
        List<Map<String, Object>> rawActivity = userRecordMapper.selectDailyActivity(
            effectiveUserId,
                effectiveSubjectId,
                startDate.toString(),
                endDate.toString()
        );
        Map<String, Map<String, Object>> activityMap = new HashMap<>();
        for (Map<String, Object> row : rawActivity) {
            if (row.get("statDate") == null) {
                continue;
            }
            String key = String.valueOf(row.get("statDate"));
            activityMap.put(key, row);
        }
        List<Map<String, Object>> activity = new ArrayList<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("M/d");
        for (int i = 0; i < 30; i++) {
            LocalDate date = startDate.plusDays(i);
            String key = date.toString();
            Map<String, Object> row = activityMap.get(key);
            int newCount = row == null ? 0 : ((Number) row.getOrDefault("newCount", 0)).intValue();
            int reviewCount = row == null ? 0 : ((Number) row.getOrDefault("reviewCount", 0)).intValue();
            Map<String, Object> item = new HashMap<>();
            item.put("date", formatter.format(date));
            item.put("newCount", newCount);
            item.put("reviewCount", reviewCount);
            activity.add(item);
        }
        report.put("activity", activity);

        return AjaxResult.success(report);
    }
}
