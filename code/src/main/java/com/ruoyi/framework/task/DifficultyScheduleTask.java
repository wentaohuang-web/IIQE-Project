package com.ruoyi.framework.task;

import com.ruoyi.system.service.IQuestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * P1-1: T+1 定时任务 — 每日凌晨2点自动重算全库题目难度
 * design.md §2.4: 难度自适应分级
 * 触发条件: 每天 02:00:00
 * 算法: <15% → 0(简单), 15-40% → 1(普通), 40-70% → 2(困难), ≥70% → 3(地狱)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DifficultyScheduleTask {

    private final IQuestionService questionService;

    @Scheduled(cron = "0 0 2 * * ?")
    public void recalculateDifficulty() {
        log.info("[T+1定时任务] 开始重算全库题目难度...");
        try {
            String result = questionService.recalculateDifficulty();
            log.info("[T+1定时任务] 难度重算完成: {}", result);
        } catch (Exception e) {
            log.error("[T+1定时任务] 难度重算异常", e);
        }
    }
}
