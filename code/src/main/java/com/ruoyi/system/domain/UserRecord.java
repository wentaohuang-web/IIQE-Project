package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户做题记录实体 (对应 sys_user_record 表)
 * design.md §5: 包含算法心跳字段 interval_days, next_review, lapses, is_mastered, learning_step
 */
@Data
public class UserRecord {
    private Long id;
    private Long userId;
    private Long questionId;
    private Long subjectId;
    private Long chapterId;
    private Long courseId;
    /** 用户作答 */
    private String userAnswer;
    /** 是否正确 */
    private Boolean isCorrect;
    /** 作答用时（毫秒） */
    private Long durationMs;
    /** practice / mock */
    private String mode;

    // ---------- 间隔重复算法核心字段 ----------
    /** 复习间隔(天) */
    private Double intervalDays;
    /** 下次复习时间戳(ms) */
    private Long nextReview;
    /** 累计答错次数 */
    private Integer lapses;
    /** 是否已掌握 (秒懂) */
    private Boolean isMastered;
    /** 0:正常, 1:纠错队列 */
    private Integer learningStep;
    /** 复习调度口径版本 */
    private String scheduleVersion;
    /** P1-5: 是否已归档 (考试重置/二战时逻辑删除) */
    private Boolean isArchived;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
