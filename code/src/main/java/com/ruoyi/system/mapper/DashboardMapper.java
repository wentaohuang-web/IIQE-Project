package com.ruoyi.system.mapper;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

/**
 * 仪表盘统计 Mapper
 */
@Mapper
public interface DashboardMapper {

    Integer countUsers();

    Integer countQuestions();

    /** 今日答题量 (从 user_record 表按日期过滤) */
    Integer countTodayAnswers();

    /** 高错题数量 (attempts>=10 且 错率>=70%) */
    Integer countHighErrorQuestions();

    /** 各科目热度 (实际做题量聚合) */
    List<Map<String, Object>> selectSubjectHeat();
}
