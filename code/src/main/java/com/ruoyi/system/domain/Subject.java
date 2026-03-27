package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 具体科目/试卷实体 (对应 sys_subject 表)
 * design.md §1.1: courseId 通常代指此层级（具体科目 ID）
 */
@Data
public class Subject {
    private Long id;
    private Long courseId;
    private String code;
    private String name;
    private String shortName;
    private String coverUrl;
    private String tags;
    private Integer totalQuestions;
    /** 全真模考总题量 */
    private Integer mockTotalQuestions;
    /** 全真模考限时(分) */
    private Integer mockDurationMinutes;
    private String description;
    private Integer status;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
}
