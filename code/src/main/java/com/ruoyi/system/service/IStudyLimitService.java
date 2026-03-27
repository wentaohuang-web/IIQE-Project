package com.ruoyi.system.service;

/**
 * 每日刷题限额服务接口
 * design.md + 参考代码: DAILY_FREE_QUESTION_LIMIT = 20
 * 非 VIP 用户每日限额校验, VIP 用户不限
 */
public interface IStudyLimitService {

    /**
     * 检查用户今日是否还有免费刷题额度 (不消耗)
     * @return true=有额度可用, false=已用尽
     */
    boolean checkDailyLimit(Long userId);

    /**
     * 消耗一次额度并检查 (原子操作)
     * @return true=消耗成功, false=已用尽
     */
    boolean incrementAndCheckDailyLimit(Long userId);

    /**
     * 获取用户今日已用额度
     */
    int getTodayUsedCount(Long userId);

    /**
     * 获取用户今日剩余额度 (limit - used)
     * VIP 返回 Integer.MAX_VALUE
     */
    int getRemainingQuota(Long userId);
}
