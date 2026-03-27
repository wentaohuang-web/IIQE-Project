package com.ruoyi.system.service.impl;

import com.ruoyi.system.domain.SysAppUser;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.AppUserMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.IAppUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AppUserServiceImpl implements IAppUserService {

    private final AppUserMapper appUserMapper;
    private final UserLearningMapper userLearningMapper;
    private final UserRecordMapper userRecordMapper;

    // ---- 注册用户 ----

    @Override
    public List<SysAppUser> listRegisterUsers(String keyword, String memberType) {
        return appUserMapper.selectRegisterUserList(keyword, memberType);
    }

    @Override
    public String exportRegisterUsersCsv(String keyword, String memberType) {
        List<SysAppUser> list = listRegisterUsers(keyword, memberType);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("id,nickname,openid,phone,memberType,memberExpireAt,trialCount,dailyLimit\n");
        for (SysAppUser u : list) {
            sb.append(u.getId()).append(",")
                    .append(u.getNickname()).append(",")
                    .append(u.getOpenid()).append(",")
                    .append(u.getPhone()).append(",")
                    .append(u.getMemberType()).append(",")
                    .append(u.getMemberExpireAt()).append(",")
                    .append(u.getTrialCount()).append(",")
                    .append(u.getDailyLimit()).append("\n");
        }
        return sb.toString();
    }

    @Override
    public void renewUser(Long id, String expireAt) {
        appUserMapper.renewUser(id, expireAt);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id) {
        userRecordMapper.deleteByUserId(id);
        userLearningMapper.deleteByUserId(id);
        appUserMapper.deleteUserById(id);
    }

    // ---- 学习用户 ----

    @Override
    public List<UserLearning> listLearningUsers(Long subjectId, String status) {
        return userLearningMapper.selectLearningUserList(subjectId, status);
    }

    @Override
    public String exportLearningUsersCsv(Long subjectId, String status) {
        List<UserLearning> list = listLearningUsers(subjectId, status);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("userId,nickname,subjectName,examDate,progressRate,predictedScore,predictedStatus,bestMockScore\n");
        for (UserLearning l : list) {
            sb.append(l.getUserId()).append(",")
                    .append(l.getNickname()).append(",")
                    .append(l.getSubjectName()).append(",")
                    .append(l.getExamDate()).append(",")
                    .append(l.getProgressRate()).append(",")
                    .append(l.getPredictedScore()).append(",")
                    .append(l.getPredictedStatus()).append(",")
                    .append(l.getBestMockScore()).append("\n");
        }
        return sb.toString();
    }

    @Override
    public Map<String, Object> learningReport(Long userId) {
        UserLearning learning = userLearningMapper.selectLearningReport(userId);
        Map<String, Object> report = new HashMap<>();
        if (learning != null) {
            report.put("userId", learning.getUserId());
            report.put("nickname", learning.getNickname());
            report.put("examDate", learning.getExamDate());
            report.put("progressRate", learning.getProgressRate());
            report.put("predictedScore", learning.getPredictedScore());
            report.put("predictedStatus", learning.getPredictedStatus());
            report.put("bestMockScore", learning.getBestMockScore());
        }
        // 从 user_records 按章节维度聚合薄弱点
        List<Map<String, Object>> weakPoints = new java.util.ArrayList<>();
        if (learning != null && learning.getSubjectId() != null) {
            List<Map<String, Object>> chapterStats = userRecordMapper.selectChapterStats(userId, learning.getSubjectId());
            for (Map<String, Object> stat : chapterStats) {
                int total = ((Number) stat.getOrDefault("totalQuestions", 0)).intValue();
                int passed = ((Number) stat.getOrDefault("passedCount", 0)).intValue();
                if (total > 0) {
                    double correctRate = (double) passed / total;
                    if (correctRate < 0.6) { // 低于60%正确率视为薄弱
                        Map<String, Object> wp = new HashMap<>();
                        wp.put("chapterId", stat.get("chapterId"));
                        wp.put("totalQuestions", total);
                        wp.put("correctRate", Math.round(correctRate * 1000) / 10.0);
                        weakPoints.add(wp);
                    }
                }
            }
        }
        report.put("weakPoints", weakPoints);
        report.put("recommendation", weakPoints.isEmpty()
                ? "目前各章节表现均衡，继续保持！"
                : "以下章节正确率偏低，建议重点复习");
        return report;
    }

    @Override
    public void resetLearning(Long userId) {
        userLearningMapper.resetLearning(userId);
    }
}
