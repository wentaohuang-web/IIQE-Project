package com.ruoyi.system.service;

/**
 * 精选千题 Scope 服务接口
 * design.md §2.2: 题库动态降维 — 生成容量预设为 1000 题的个人 Scope
 */
public interface IScopeService {

    /**
     * 获取用户的 Scope (若不存在则自动生成)
     * @param userId    用户ID
     * @param subjectId 科目ID
     * @param isRetake  是否二战 (携带复仇者梯队)
     * @return 返回题目ID集合 (已缓存到内存)
     */
    java.util.Set<Long> getOrGenerateScope(Long userId, Long subjectId, boolean isRetake);

    /**
     * 主动生成/刷新 Scope
     * design.md §2.2: 四梯队级联筛选 + 弹性名额流转
     */
    void generateScope(Long userId, Long subjectId, boolean isRetake);

    /**
     * 清除用户的 Scope 缓存 (用于考试重置/二战)
     */
    void clearScope(Long userId, Long subjectId);
}
