package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.UserLearning;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 用户学习概况 Mapper
 */
@Mapper
public interface UserLearningMapper {

    List<UserLearning> selectLearningUserList(@Param("subjectId") Long subjectId,
                                              @Param("status") String status);

    UserLearning selectLearningReport(@Param("userId") Long userId);

    /** 按用户+科目查询学习概况 */
    UserLearning selectByUserAndSubject(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    int resetLearning(@Param("userId") Long userId);

    int deleteByUserId(@Param("userId") Long userId);

    /** 更新预测分与状态 (design.md §2.3) */
    int updatePrediction(@Param("userId") Long userId, @Param("subjectId") Long subjectId,
                          @Param("predictedScore") double predictedScore, @Param("predictedStatus") String predictedStatus);

    /** B-P1-4: 同时更新预测分、状态和进度率 */
    int updatePredictionAndProgress(@Param("userId") Long userId, @Param("subjectId") Long subjectId,
                                     @Param("predictedScore") double predictedScore,
                                     @Param("predictedStatus") String predictedStatus,
                                     @Param("progressRate") double progressRate);

    /** 更新最佳模考分 (仅当新分数更高时) */
    int updateBestMockScore(@Param("userId") Long userId, @Param("subjectId") Long subjectId,
                             @Param("score") double score);

    /** 重置指定科目的学习概况 (预测分/进度/最佳分归零) */
    int resetBySubject(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** 更新考试日期 */
    int updateExamDate(@Param("userId") Long userId, @Param("subjectId") Long subjectId,
                       @Param("examDate") String examDate);

    /** 新增学习概况并写入考试日期 */
    int insertLearning(@Param("userId") Long userId, @Param("subjectId") Long subjectId,
                       @Param("examDate") String examDate);

    /** 模考存根预热用户池 */
    List<Map<String, Object>> selectUserSubjectPairsForPreheat(@Param("limit") int limit);
}
