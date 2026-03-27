package com.ruoyi.system.domain.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import javax.validation.constraints.NotNull;
import lombok.Data;
import java.util.List;

/**
 * C端批量获取题目请求 DTO
 * design.md §6.1: GET /api/questions/batch
 */
@Data
public class QuestionBatchDTO {
    /** 科目ID (必传, 前端可能传 courseId) */
    @NotNull(message = "科目ID不能为空")
    @JsonAlias("courseId")
    private Long subjectId;

    /** 客户端本地队列中已有的题目ID，用于防重拉 */
    private List<Long> excludeIds;

    /** 每批数量，默认20 (前端传 limit, 后端字段 size) */
    @JsonAlias("limit")
    private Integer size;

    /** 考试剩余天数(由前端传入或后端算) */
    private Double daysLeft;
}
