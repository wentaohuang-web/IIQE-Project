package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.Question;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 题目 Mapper
 */
@Mapper
public interface QuestionMapper {

    List<Question> selectQuestionList(@Param("subjectId") Long subjectId,
                                     @Param("difficulty") Integer difficulty,
                                     @Param("status") Integer status,
                                     @Param("keyword") String keyword);

    Question selectQuestionById(@Param("id") Long id);

    List<Question> findBySubjectAndChapterAndContent(@Param("subjectId") Long subjectId,
                                                     @Param("chapterId") Long chapterId,
                                                     @Param("content") String content);

    int insertQuestion(Question question);

    int updateQuestion(Question question);

    int deleteQuestionById(@Param("id") Long id);

    /** 仅更新难度字段（批量重算场景） */
    int updateDifficulty(@Param("id") Long id, @Param("difficulty") Integer difficulty);

    /** 累加统计字段 */
    int increaseStats(@Param("id") Long id, @Param("attempts") int attempts, @Param("errors") int errors);

    // ======== C端批量抽题 ========

    /** 按章节+高错率抽题 (避坑指南) */
    List<Long> findHighErrorByChapter(@Param("subjectId") Long subjectId,
                                       @Param("chapterId") Long chapterId,
                                       @Param("excludeIds") List<Long> excludeIds,
                                       @Param("limit") int limit);

    /** 按章节抽最新录入题 */
    List<Long> findNewByChapter(@Param("subjectId") Long subjectId,
                                 @Param("chapterId") Long chapterId,
                                 @Param("excludeIds") List<Long> excludeIds,
                                 @Param("limit") int limit);

    /** 按章节随机补齐(冷启动兜底) */
    List<Long> findRandomByChapter(@Param("subjectId") Long subjectId,
                                    @Param("chapterId") Long chapterId,
                                    @Param("excludeIds") List<Long> excludeIds,
                                    @Param("limit") int limit);

    /**
     * P0+P1: 按章节 + 难度范围 + Scope 限定随机抽题
     * design.md §2.5 三三制配比 + §2.2 Scope 过滤
     */
    List<Long> findRandomByChapterInScope(@Param("subjectId") Long subjectId,
                                           @Param("chapterId") Long chapterId,
                                           @Param("excludeIds") List<Long> excludeIds,
                                           @Param("scopeIds") List<Long> scopeIds,
                                           @Param("diffMin") int diffMin,
                                           @Param("diffMax") int diffMax,
                                           @Param("limit") int limit);

    /** 批量更新难度字段 (P1: 消除 N+1) */
    int batchUpdateDifficulty(@Param("ids") List<Long> ids, @Param("difficulty") int difficulty);

    /** 批量查询题目详情 */
    List<Question> selectQuestionsByIds(@Param("ids") List<Long> ids);

    /** B-P1-9: 轻量查询，只取 id/stats_attempts/stats_errors，用于难度重算 */
    List<Question> selectQuestionStatsOnly();

    /** 按科目查询必做题(押题) */
    List<Long> findMustDoIds(@Param("subjectId") Long subjectId, @Param("excludeIds") List<Long> excludeIds);

    /** 按章节随机抽题(模考) */
    List<Long> findRandomForMock(@Param("subjectId") Long subjectId,
                                  @Param("chapterId") Long chapterId,
                                  @Param("excludeIds") List<Long> excludeIds,
                                  @Param("limit") int limit);

    /** 查高错题数量(仪表盘) */
    Integer countHighErrorQuestions(@Param("minAttempts") int minAttempts, @Param("minErrorRate") double minErrorRate);

    /** 今日答题量(仪表盘) */
    Integer countTodayAnswers();

    // ======== C端题库浏览器 (design.md §2.7) ========

    /** 按科目+章节+状态筛选题目列表 (浏览器模式) */
    List<Question> selectExplorerList(@Param("subjectId") Long subjectId,
                                      @Param("chapterId") Long chapterId,
                                      @Param("difficultyFilter") Integer difficultyFilter,
                                      @Param("questionIds") List<Long> questionIds,
                                      @Param("limit") int limit,
                                      @Param("offset") int offset);

    /** 按科目+章节统计题目总数 (分页辅助) */
    int countExplorerList(@Param("subjectId") Long subjectId,
                          @Param("chapterId") Long chapterId,
                          @Param("questionIds") List<Long> questionIds);
}
