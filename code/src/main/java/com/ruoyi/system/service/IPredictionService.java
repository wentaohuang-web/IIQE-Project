package com.ruoyi.system.service;

/**
 * 预测分服务接口
 * design.md §2.3: 学习能力量化
 */
public interface IPredictionService {

    /**
     * 异步计算并更新预测分 (P1: @Async)
     * 不阻塞提交链路, 结果写入 sys_user_learning 表
     */
    void updatePredictionAsync(Long userId, Long subjectId);

    /**
     * 同步计算并更新预测分 (用于需要立即获取结果的场景)
     * @return 最新预测分
     */
    double updatePrediction(Long userId, Long subjectId);

    /**
     * 获取当前预测分 (先查 Redis 缓存, miss 时 fallback DB)
     */
    double getPrediction(Long userId, Long subjectId);

    /**
     * 清除预测分 Redis 缓存 (用于考试重置/二战)
     * design.md §3.5: resetExam 需清除 score:{userId}:{subjectId}
     */
    void clearPredictionCache(Long userId, Long subjectId);
}
