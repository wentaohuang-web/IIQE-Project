package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 题目反馈/举报实体 (对应 question_reports 表)
 */
@Data
public class QuestionReport {
    private Long id;
    private Long questionId;
    private Long userId;
    /** error / unclear / duplicate / other */
    private String type;
    private String content;
    /** pending / resolved / rejected */
    private String status;
    private String resolveRemark;
    private LocalDateTime createTime;
    private LocalDateTime resolveTime;

    // ---------- 关联查询冗余字段 ----------
    private String nickname;
    private String questionContent;
}
