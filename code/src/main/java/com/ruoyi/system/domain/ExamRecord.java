package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 模拟考试记录实体 (对应 sys_exam_record 表)
 * design.md §5: 存储用户每次模考的得分、耗时及试卷快照
 */
@Data
public class ExamRecord {
    private Long id;
    private Long userId;
    private Long subjectId;
    private Long courseId;
    /** P1-3: 试卷唯一标识 (前端 UUID, 幂等去重) */
    private String paperId;
    /** 得分（百分比 0-100） */
    private Double score;
    /** 总题数 */
    private Integer totalQuestions;
    /** 正确题数 */
    private Integer correctCount;
    /** 耗时（秒） */
    private Integer durationSeconds;
    /** 试卷详情 JSON (题号、对错、用户答案) */
    private String questionDetails;
    /** 预测分口径版本 */
    private String predictionVersion;
    private LocalDateTime createTime;

    // ---------- 关联查询冗余字段 ----------
    private String nickname;
    private String subjectName;
}
