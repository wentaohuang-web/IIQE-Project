package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.IPredictionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * C端用户学情概览接口
 * design.md §4.1: 五维度诊断可视化
 */
@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final UserLearningMapper userLearningMapper;
    private final UserRecordMapper userRecordMapper;
    private final IPredictionService predictionService;

    /**
     * 获取学习概况 (预测分、进度、最佳模考分)
     * design.md §4.1: GET /api/profile/summary
     */
    @GetMapping("/summary")
    public AjaxResult summary(@RequestParam Long subjectId) {
        Long userId = SecurityUtils.getUserId();
        UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
        Map<String, Object> result = new HashMap<>();
        if (learning != null) {
            result.put("examDate", learning.getExamDate());
            result.put("progressRate", learning.getProgressRate());
            result.put("predictedScore", learning.getPredictedScore());
            result.put("predictedStatus", learning.getPredictedStatus());
            result.put("bestMockScore", learning.getBestMockScore());
        }
        return AjaxResult.success(result);
    }

    /**
     * 获取各章节正确率 (薄弱点分析、雷达图数据源)
     * design.md §4.1: GET /api/profile/chapter-stats
     */
    @GetMapping("/chapter-stats")
    public AjaxResult chapterStats(@RequestParam Long subjectId) {
        Long userId = SecurityUtils.getUserId();
        List<Map<String, Object>> stats = userRecordMapper.selectChapterStats(userId, subjectId);
        // 补充正确率计算
        for (Map<String, Object> stat : stats) {
            int total = ((Number) stat.getOrDefault("totalQuestions", 0)).intValue();
            int passed = ((Number) stat.getOrDefault("passedCount", 0)).intValue();
            stat.put("correctRate", total > 0 ? Math.round(passed * 1000.0 / total) / 10.0 : 0);
        }
        return AjaxResult.success(stats);
    }

    /**
     * 获取用户薄弱点 (正确率<60%的章节列表)
     * design.md §4.1: GET /api/profile/weak-points
     */
    @GetMapping("/weak-points")
    public AjaxResult weakPoints(@RequestParam Long subjectId) {
        Long userId = SecurityUtils.getUserId();
        List<Map<String, Object>> chapterStats = userRecordMapper.selectChapterStats(userId, subjectId);
        List<Map<String, Object>> weakPoints = new ArrayList<>();
        for (Map<String, Object> stat : chapterStats) {
            int total = ((Number) stat.getOrDefault("totalQuestions", 0)).intValue();
            int passed = ((Number) stat.getOrDefault("passedCount", 0)).intValue();
            if (total > 0) {
                double correctRate = (double) passed / total;
                if (correctRate < 0.6) {
                    Map<String, Object> wp = new HashMap<>();
                    wp.put("chapterId", stat.get("chapterId"));
                    wp.put("totalQuestions", total);
                    wp.put("correctRate", Math.round(correctRate * 1000) / 10.0);
                    weakPoints.add(wp);
                }
            }
        }
        return AjaxResult.success(weakPoints);
    }

    /**
     * 手动刷新预测分
     * design.md §2.3: POST /api/profile/refresh-prediction
     */
    @PostMapping("/refresh-prediction")
    public AjaxResult refreshPrediction(@RequestParam Long subjectId) {
        Long userId = SecurityUtils.getUserId();
        double score = predictionService.updatePrediction(userId, subjectId);
        return AjaxResult.success(CompatUtils.mapOf("predictedScore", score));
    }

    /**
     * P1-6: 课程面板预测数据 (course.js 用)
     * GET /api/profile/course-dashboard
     * 返回: 预测分、进度率、最佳模考分、已做题数、总题数估算
     */
    @GetMapping("/course-dashboard")
    public AjaxResult courseDashboard(@RequestParam Long subjectId) {
        Long userId = SecurityUtils.getUserId();
        UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);

        Map<String, Object> data = new HashMap<>();
        if (learning != null) {
            data.put("predictedScore", learning.getPredictedScore());
            data.put("predictedStatus", learning.getPredictedStatus());
            data.put("progressRate", learning.getProgressRate());
            data.put("bestMockScore", learning.getBestMockScore());
            data.put("examDate", learning.getExamDate());
        }

        // 池状态统计
        List<Long> doneIds = userRecordMapper.selectDoneQuestionIds(userId, subjectId);
        List<Long> masteredIds = userRecordMapper.selectMasteredQuestionIds(userId, subjectId);
        data.put("doneCount", doneIds.size());
        data.put("masteredCount", masteredIds.size());

        return AjaxResult.success(data);
    }
}
