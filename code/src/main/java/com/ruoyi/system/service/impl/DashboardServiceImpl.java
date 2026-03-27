package com.ruoyi.system.service.impl;

import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.DashboardMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.service.IDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements IDashboardService {

    private final DashboardMapper dashboardMapper;
    private final UserLearningMapper userLearningMapper;

    @Override
    public Map<String, Object> overview() {
        Integer users = dashboardMapper.countUsers();
        Integer questions = dashboardMapper.countQuestions();
        Integer todayAnswers = dashboardMapper.countTodayAnswers();
        Integer highErrorCount = dashboardMapper.countHighErrorQuestions();
        return CompatUtils.mapOf(
                "totalUsers", users == null ? 0 : users,
                "todayAnswers", todayAnswers == null ? 0 : todayAnswers,
                "newHighErrorQuestions", highErrorCount == null ? 0 : highErrorCount,
                "questionCount", questions == null ? 0 : questions
        );
    }

    @Override
    public List<Map<String, Object>> subjectHeat() {
        // 改用实际做题量聚合, 不再使用 totalQuestions 静态字段
        return dashboardMapper.selectSubjectHeat();
    }

    @Override
    public List<Map<String, Object>> alerts() {
        List<Map<String, Object>> list = new ArrayList<>();

        // 1. 高风险考生预警
        List<UserLearning> riskUsers = userLearningMapper.selectLearningUserList(null, "risk");
        if (!riskUsers.isEmpty()) {
            list.add(CompatUtils.mapOf("type", "risk_user", "message", "存在高风险考生：" + riskUsers.size() + "人"));
        }

        // 2. 高错题预警 (通过 SQL 查询, 不再内存全表扫描)
        Integer highError = dashboardMapper.countHighErrorQuestions();
        if (highError != null && highError > 0) {
            list.add(CompatUtils.mapOf("type", "high_error", "message", "高错题预警：" + highError + "题"));
        }

        if (list.isEmpty()) {
            list.add(CompatUtils.mapOf("type", "normal", "message", "系统运行正常"));
        }
        return list;
    }
}
