package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.UserRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 用户做题记录 Mapper (C端 + B端共用)
 * design.md §5: user_records 核心神经元
 */
@Mapper
public interface UserRecordMapper {

    /** 按 user+question 查询唯一记录 (UPSERT 场景) */
    UserRecord selectByUserAndQuestion(@Param("userId") Long userId, @Param("questionId") Long questionId);

    /** P1: 批量查询用户对多道题的记录 (消除 N+1) */
    List<UserRecord> selectByUserAndQuestionIds(@Param("userId") Long userId,
                                                 @Param("questionIds") List<Long> questionIds);

    UserRecord selectByUserAndSubjectAndQuestion(@Param("userId") Long userId,
                                                 @Param("subjectId") Long subjectId,
                                                 @Param("questionId") Long questionId);

    /** 插入新记录 */
    int insertRecord(UserRecord record);

    /** 更新记录（间隔重复字段） */
    int updateRecord(UserRecord record);

    /** 查询待复习题目ID列表 (nextReview <= now 且未掌握) */
    List<Long> selectReviewQuestionIds(@Param("userId") Long userId,
                                        @Param("subjectId") Long subjectId,
                                        @Param("now") long now,
                                        @Param("limit") int limit,
                                        @Param("excludeIds") List<Long> excludeIds);

    /** 查询用户在某科目已做过的所有题目ID */
    List<Long> selectDoneQuestionIds(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** 撤销掌握状态 (undo mastered) */
    int undoMastered(@Param("userId") Long userId, @Param("questionId") Long questionId,
                     @Param("nextReview") long nextReview);

    /** 按章节统计正确率 (预测分计算用) */
    List<Map<String, Object>> selectChapterStats(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** 查询高错题ID (二战复仇者, lapses DESC) */
    List<Long> selectHardQuestionIds(@Param("userId") Long userId, @Param("subjectId") Long subjectId,
                                      @Param("minLapses") int minLapses, @Param("limit") int limit);

    /** 按用户ID删除 (用户删除级联) */
    int deleteByUserId(@Param("userId") Long userId);

    /** 按科目删除所有记录 (考试重置/二战) */
    int deleteByUserAndSubject(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** P1-5: 按科目逻辑归档 (is_archived=1), 替代物理删除 */
    int archiveByUserAndSubject(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** 查用户在某科目下已掌握的题目ID */
    List<Long> selectMasteredQuestionIds(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** 查用户在某科目下学习中(非新题且未掌握)的题目ID */
    List<Long> selectLearningQuestionIds(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** 统计待复习题数 (nextReview <= now, 未掌握, 未归档) */
    int countDueQuestions(@Param("userId") Long userId, @Param("subjectId") Long subjectId, @Param("now") long now);

    /** B-P1-4: 统计已做题数 (进度率计算用) */
    int countDoneQuestions(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** B-AUDIT-1: 检测是否存在归档记录 (判断是否为二战用户, 决定 Scope isRetake 参数) */
    int countArchivedRecords(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    /** 30天逐日活跃度统计 (新题/复习) */
    List<Map<String, Object>> selectDailyActivity(@Param("userId") Long userId,
                                                  @Param("subjectId") Long subjectId,
                                                  @Param("startDate") String startDate,
                                                  @Param("endDate") String endDate);
}
