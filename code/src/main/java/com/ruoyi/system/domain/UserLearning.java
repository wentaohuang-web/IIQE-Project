package com.ruoyi.system.domain;

import lombok.Data;

/**
 * 用户学习概况实体 (对应 sys_user_learning 表)
 * 用于后台管理页面展示学习摘要
 */
@Data
public class UserLearning {
    private Long id;
    private Long userId;
    private Long subjectId;
    private String examDate;
    private Double progressRate;
    private Double predictedScore;
    /** risk / warning / pass */
    private String predictedStatus;
    private Double bestMockScore;

    // ---------- 关联查询冗余字段 ----------
    private String nickname;
    private String openid;
    private String subjectName;
}
