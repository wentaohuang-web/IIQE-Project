package com.ruoyi.common.constant;

/**
 * 学习模块常量
 * design.md §2.8: 参数治理与配置中心规范
 */
public final class StudyConstant {

    private StudyConstant() {}

    // ---- 间隔重复算法 ----
    public static final double ONE_DAY_MS = 24 * 60 * 60 * 1000.0;
    public static final double MULTIPLIER_MIN = 0.9;
    public static final double MULTIPLIER_MAX = 1.5;
    public static final double BASE_MULTIPLIER = 1.2;
    public static final long DURATION_FAST_MS = 10_000;
    public static final long DURATION_SLOW_MS = 60_000;
    /** 纠错后的短间隔(天) = 6小时 */
    public static final double CORRECTION_INTERVAL = 0.25;
    /** 答错时回看间隔(天) = 1分钟 */
    public static final double WRONG_INTERVAL = 1.0 / (24 * 60);

    // ---- Scope 配额 ----
    public static final int SCOPE_TARGET_TOTAL = 1000;
    public static final int SCOPE_RETAKE_QUOTA = 100;
    public static final int SCOPE_ERROR_POOL_QUOTA = 400;
    public static final int SCOPE_NEW_POOL_QUOTA = 300;

    // ---- 预测分 ----
    public static final double PREDICTION_MAX_DELTA = 2.0;
    public static final int PREDICTION_MIN_SAMPLE = 5;

    // ---- 反作弊 ----
    public static final double EMA_ALPHA = 0.2;
    public static final double SPEED_ANOMALY_RATIO = 0.2;

    // ---- 冷启动 ----
    public static final int COLD_START_ATTEMPTS = 10;

    // ---- 批次 ----
    public static final int DEFAULT_BATCH_SIZE = 20;
    public static final int BATCH_REVIEW_COUNT = 10;
    public static final int BATCH_NEW_COUNT = 5;

    // ---- score 含义 ----
    public static final int SCORE_WRONG = 0;
    public static final int SCORE_CORRECT = 1;
    public static final int SCORE_MASTERED = 2;

    // ---- 题目状态 ----
    public static final int QUESTION_STATUS_NORMAL = 1;
    public static final int QUESTION_STATUS_REPORTED = 2;
}
