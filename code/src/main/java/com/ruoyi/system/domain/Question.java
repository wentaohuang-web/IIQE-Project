package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 题库实体 (对应 sys_question 表)
 * design.md §5: 使用 JSON 字段 options 适配变长选项
 */
@Data
public class Question {
    private Long id;
    private Long courseId;
    private Long subjectId;
    private Long chapterId;
    /** 题目内容 */
    private String content;
    /** 选项 JSON Array: [{"label":"A","content":"..."}] */
    private String options;
    /** 正确答案 */
    private String answer;
    /** 题目解析 */
    private String analysis;
    /** 参考章节 */
    private String reference;
    /** 难度等级 (0-3) */
    private Integer difficulty;
    /** 基于字数的物理阅读时间下限(毫秒) */
    private Integer minDurationMs;
    /** 全网累计做题次数 */
    private Long statsAttempts;
    /** 全网累计答错次数 */
    private Long statsErrors;
    /** 是否必做(押题) 0/1 */
    private Integer isMustDo;
    /** 状态 1:正常/上架, 2:用户报错/下架中 */
    private Integer status;
    /** 难度算法口径版本 */
    private String difficultyVersion;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;

    // ---------- 关联查询冗余字段 ----------
    /** 科目名称 (列表查询时 JOIN sys_subject) */
    private String subjectName;
    /** 章节名称 (列表查询时 JOIN sys_chapter) */
    private String chapterName;
}
