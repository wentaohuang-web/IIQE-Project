package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.QuestionReport;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 题目报错 Mapper
 */
@Mapper
public interface QuestionReportMapper {

    int insertReport(QuestionReport report);

    List<QuestionReport> selectReportList(@Param("status") String status, @Param("questionId") Long questionId);

    List<QuestionReport> selectUserReportList(@Param("userId") Long userId, @Param("type") String type);

    QuestionReport selectById(@Param("id") Long id);

    int updateReportStatus(@Param("id") Long id, @Param("status") String status,
                           @Param("resolveRemark") String resolveRemark);

    /** B-P1-8: 查询某题的举报数量(熔断阈值判断) */
    int countByQuestionId(@Param("questionId") Long questionId);
}
