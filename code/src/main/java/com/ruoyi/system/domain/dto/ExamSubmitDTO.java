package com.ruoyi.system.domain.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import javax.validation.constraints.NotNull;
import lombok.Data;
import java.util.List;

/**
 * 模考提交 DTO
 * design.md §2.6: 全真模考数据回流
 */
@Data
public class ExamSubmitDTO {
    @NotNull(message = "科目ID不能为空")
    @JsonAlias("courseId")
    private Long subjectId;

    /** P1-3: 试卷唯一标识, 用于幂等去重 (前端生成 UUID) */
    private String paperId;

    /** 耗时(秒) */
    @NotNull(message = "耗时不能为空")
    @JsonAlias("duration")
    private Integer durationSeconds;

    /** 每道题的作答详情 */
    @NotNull(message = "作答详情不能为空")
    @JsonAlias("details")
    private List<ExamAnswerItem> answers;

    @Data
    public static class ExamAnswerItem {
        private Long questionId;
        private String userAnswer;
        private Boolean isCorrect;
        @JsonAlias("duration")
        private Long durationMs;

        /**
         * P0-5: 兼容前端 score 字段 (0=错, 1=对)
         * 前端 exam.js calculateScore() 发送 score: 0/1, 后端原字段为 isCorrect: Boolean
         * 此 setter 实现: 收到 score 时自动填充 isCorrect, 保证双字段兼容
         */
        private Integer score;

        public void setScore(Integer score) {
            this.score = score;
            if (score != null && this.isCorrect == null) {
                this.isCorrect = score > 0;
            }
        }

        /** P0-5: 如果前端只发 score 未发 isCorrect, 也能正确返回 */
        public Boolean getIsCorrect() {
            if (this.isCorrect != null) return this.isCorrect;
            if (this.score != null) return this.score > 0;
            return null;
        }
    }
}
