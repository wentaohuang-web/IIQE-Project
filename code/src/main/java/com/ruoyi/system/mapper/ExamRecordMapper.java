package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.ExamRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 模考记录 Mapper
 */
@Mapper
public interface ExamRecordMapper {

    int insertExamRecord(ExamRecord record);

    List<ExamRecord> selectByUser(@Param("userId") Long userId, @Param("subjectId") Long subjectId);

    ExamRecord selectById(@Param("id") Long id);

    /** P1-3: 按 paperId 检查幂等 (防重复提交) */
    boolean existsByPaperId(@Param("paperId") String paperId);

    /** 按用户+科目删除模考记录 (考试重置/二战) */
    int deleteByUserAndSubject(@Param("userId") Long userId, @Param("subjectId") Long subjectId);
}
