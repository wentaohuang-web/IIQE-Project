package com.ruoyi.system.domain.vo;

import lombok.Data;

/**
 * 答题提交结果视图
 */
@Data
public class StudySubmitVO {
    /** 是否为首刷 (First Attempt) */
    private Boolean isFirstAttempt;
    /** 下次复习时间戳 */
    private Long nextReview;
    /** 当前间隔天数 */
    private Double intervalDays;
    /** 是否已掌握 */
    private Boolean isMastered;
    /** 更新后的预测分 (如果有变化) */
    private Double predictedScore;
    /** 是否被反作弊拦截(不入全局统计) */
    private Boolean cheated;
    /** 今日剩余额度 (前端 study.js 用于同步本地计数) */
    private Integer remainingQuota;
}
