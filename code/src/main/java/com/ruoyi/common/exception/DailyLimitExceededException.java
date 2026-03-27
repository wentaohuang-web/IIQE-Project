package com.ruoyi.common.exception;

/**
 * 每日免费题量限额已用尽异常
 * design.md §3.2 + 参考代码: DAILY_FREE_QUESTION_LIMIT
 */
public class DailyLimitExceededException extends RuntimeException {
    public DailyLimitExceededException(String message) {
        super(message);
    }
}
