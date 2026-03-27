package com.ruoyi.system.domain.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import javax.validation.constraints.NotNull;
import lombok.Data;

/**
 * C端题目报错 DTO
 * design.md §3.6: 错题上报与熔断隔离
 */
@Data
public class QuestionReportDTO {
    @NotNull(message = "题目ID不能为空")
    private Long questionId;

    /** error / unclear / duplicate / other */
    private String type;

    /** 报错原因 (前端字段名 reason, 后端字段名 content, @JsonAlias 兼容) */
    @JsonAlias("reason")
    private String content;
}
