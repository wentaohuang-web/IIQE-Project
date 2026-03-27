package com.ruoyi.system.domain.vo;

import lombok.Data;

/**
 * C端题目下发视图对象
 * design.md §6.1: 单条记录包装器 QuestionVO 内附带 UserRecord 快照
 */
@Data
public class QuestionVO {
    private Long id;
    private Long courseId;
    private Long subjectId;
    private Long chapterId;
    private String content;
    /** 选项 JSON Array */
    private String options;
    private Integer difficulty;
    /** 是否必做(押题) */
    private Integer isMustDo;
    /** 正确答案 */
    private String answer;
    /** 解析 */
    private String analysis;
    /** 参考章节 */
    private String reference;
    /** 基于字数的物理阅读时间下限(毫秒) */
    private Integer minDurationMs;

    /** 该学员对此题的状态快照 */
    private UserStateVO userState;

    @Data
    public static class UserStateVO {
        /** 是否新题 (无历史记录) */
        private Boolean isNew;
        /** 累计答错次数 */
        private Integer lapses;
        /** 0:正常, 1:纠错队列中 */
        private Integer learningStep;
        /** 是否已掌握 */
        private Boolean isMastered;
    }
}
