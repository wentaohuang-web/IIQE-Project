package com.ruoyi.system.domain.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Data;

/**
 * C端答题提交 DTO
 * design.md §6.2: POST /api/study/submit
 */
@Data
public class AnswerSubmitDTO {
    @NotNull(message = "题目ID不能为空")
    private Long questionId;

    /**
     * P0-8: 科目ID — 从 @RequestParam 迁移至 DTO body, 与前端 payload 保持一致
     * 前端以 courseId 字段名传入, 后端通过 @JsonAlias 兼容
     */
    @NotNull(message = "科目ID不能为空")
    @JsonAlias("courseId")
    private Long subjectId;

    /** 0:不会, 1:正确, 2:秒懂 */
    @NotNull(message = "得分不能为空")
    @Min(value = 0, message = "score 范围 0-2")
    @Max(value = 2, message = "score 范围 0-2")
    private Integer score;

    /** 答题用时(毫秒) */
    @NotNull(message = "答题用时不能为空")
    private Long duration;

    /** 客户端时间戳(ms) */
    private Long timestamp;

    /** 用户选择的答案 */
    private String userAnswer;

    /** 是否只读(导师查看) */
    private Boolean readonly;

    /**
     * P0-6: 客户端幂等键 — 格式: {uid}:{courseId}:{questionId}:{timestamp}
     * 后端 submitAnswer 检查重复, 防止网络重试导致的重复入库
     */
    private String clientSubmitId;
}
