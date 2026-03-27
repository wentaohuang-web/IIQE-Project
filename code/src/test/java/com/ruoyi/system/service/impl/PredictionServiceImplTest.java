package com.ruoyi.system.service.impl;

import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.framework.config.StudyAlgorithmProperties;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PredictionServiceImplTest {

    @Test
    void updatePredictionShouldApplySamplePenaltyAndDeltaClamp() {
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

        StudyAlgorithmProperties properties = new StudyAlgorithmProperties();
        properties.getPrediction().setMinSampleSize(5);
        properties.getPrediction().setMaxDeltaPerSubmit(2.0);

        Chapter chapter1 = new Chapter();
        chapter1.setId(11L);
        chapter1.setWeight(30.0);
        Chapter chapter2 = new Chapter();
        chapter2.setId(22L);
        chapter2.setWeight(70.0);
        when(chapterMapper.selectChapterList(2L)).thenReturn(CompatUtils.listOf(chapter1, chapter2));
        when(userRecordMapper.selectChapterStats(1L, 2L)).thenReturn(CompatUtils.listOf(
            CompatUtils.mapOf("chapterId", 11L, "totalQuestions", 2, "passedCount", 2),
            CompatUtils.mapOf("chapterId", 22L, "totalQuestions", 10, "passedCount", 10)
        ));
        when(valueOperations.get("score:1:2")).thenReturn("60.0");
        when(userRecordMapper.countDoneQuestions(1L, 2L)).thenReturn(123);

        PredictionServiceImpl service = new PredictionServiceImpl(
                userRecordMapper,
                chapterMapper,
                userLearningMapper,
                properties,
                stringRedisTemplate
        );

        double score = service.updatePrediction(1L, 2L);

        assertEquals(62.0, score);
        verify(userLearningMapper).updatePredictionAndProgress(1L, 2L, 62.0, "warning", 12.3);
        verify(valueOperations).set("score:1:2", "62.0", 7, TimeUnit.DAYS);
    }

    @Test
    void getPredictionShouldFallbackToDbAndBackfillRedis() {
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("score:1:2")).thenReturn(null);

        UserLearning learning = new UserLearning();
        learning.setPredictedScore(77.7);
        when(userLearningMapper.selectByUserAndSubject(1L, 2L)).thenReturn(learning);

        PredictionServiceImpl service = new PredictionServiceImpl(
                userRecordMapper,
                chapterMapper,
                userLearningMapper,
                new StudyAlgorithmProperties(),
                stringRedisTemplate
        );

        double score = service.getPrediction(1L, 2L);

        assertEquals(77.7, score);
        verify(valueOperations).set("score:1:2", "77.7", 7, TimeUnit.DAYS);
    }

    @Test
    void getPredictionShouldReturnZeroWhenRedisAndDbAreEmpty() {
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("score:1:2")).thenReturn(null);
        when(userLearningMapper.selectByUserAndSubject(1L, 2L)).thenReturn(null);

        PredictionServiceImpl service = new PredictionServiceImpl(
                userRecordMapper,
                chapterMapper,
                userLearningMapper,
                new StudyAlgorithmProperties(),
                stringRedisTemplate
        );

        double score = service.getPrediction(1L, 2L);

        assertEquals(0.0, score);
        verify(valueOperations, never()).set(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any());
    }
}
