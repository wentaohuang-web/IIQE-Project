package com.ruoyi.system.domain;

import lombok.Data;

/**
 * 科目章节实体 (对应 sys_chapter 表)
 * design.md §1.1: 所有抽题算法的权重均挂载于章节
 */
@Data
public class Chapter {
    private Long id;
    private Long courseId;
    private Long subjectId;
    private String name;
    private Integer questionCount;
    private Integer examPlannedCount;
    /** 考纲权重占比(%) */
    private Double weight;
    private Integer sortOrder;
}
