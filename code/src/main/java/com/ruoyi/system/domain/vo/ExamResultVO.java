package com.ruoyi.system.domain.vo;

import lombok.Data;
import java.util.List;

/**
 * 模考结果视图对象
 */
@Data
public class ExamResultVO {
    private Long examId;
    private Double score;
    private Integer totalQuestions;
    private Integer correctCount;
    private Integer durationSeconds;
    /** 各章节正确率统计 */
    private List<ChapterStatVO> chapterStats;

    @Data
    public static class ChapterStatVO {
        private Long chapterId;
        private String chapterName;
        private Integer total;
        private Integer correct;
        private Double correctRate;
    }
}
