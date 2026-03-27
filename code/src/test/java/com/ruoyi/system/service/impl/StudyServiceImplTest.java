package com.ruoyi.system.service.impl;

import com.ruoyi.common.constant.StudyConstant;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.framework.config.StudyAlgorithmProperties;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.domain.UserRecord;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.QuestionMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudyServiceImplTest {

    @Test
    void calculateNextReviewShouldSendWrongAnswerBackToCorrectionQueue() {
        StudyServiceImpl service = new StudyServiceImpl(
                null, null, null, null, null, null, null,
                createProperties(), null, null
        );
        UserRecord record = new UserRecord();
        record.setIntervalDays(1.0);
        record.setLapses(2);
        record.setLearningStep(0);
        record.setIsMastered(false);

        Question question = new Question();
        question.setDifficulty(1);

        ReflectionTestUtils.invokeMethod(
                service,
                "calculateNextReview",
                record,
                question,
                StudyConstant.SCORE_WRONG,
                7.0,
                3000L
        );

        assertEquals(StudyConstant.WRONG_INTERVAL, record.getIntervalDays());
        assertEquals(1, record.getLearningStep());
        assertEquals(3, record.getLapses());
        assertTrue(record.getNextReview() > System.currentTimeMillis());
    }

    @Test
    void calculateNextReviewShouldResetToSixHoursAfterCorrection() {
        StudyServiceImpl service = new StudyServiceImpl(
                null, null, null, null, null, null, null,
                createProperties(), null, null
        );
        UserRecord record = new UserRecord();
        record.setIntervalDays(1.0);
        record.setLapses(1);
        record.setLearningStep(1);
        record.setIsMastered(false);

        Question question = new Question();
        question.setDifficulty(2);

        ReflectionTestUtils.invokeMethod(
                service,
                "calculateNextReview",
                record,
                question,
                StudyConstant.SCORE_CORRECT,
                5.0,
                12000L
        );

        assertEquals(StudyConstant.CORRECTION_INTERVAL, record.getIntervalDays());
        assertEquals(0, record.getLearningStep());
        assertFalse(Boolean.TRUE.equals(record.getIsMastered()));
    }

    @Test
    void calculateNextReviewShouldMarkMasteredWhenScoreIsMastered() {
        StudyServiceImpl service = new StudyServiceImpl(
                null, null, null, null, null, null, null,
                createProperties(), null, null
        );
        UserRecord record = new UserRecord();
        record.setIntervalDays(1.0);
        record.setLapses(0);
        record.setLearningStep(0);
        record.setIsMastered(false);

        Question question = new Question();
        question.setDifficulty(0);

        ReflectionTestUtils.invokeMethod(
                service,
                "calculateNextReview",
                record,
                question,
                StudyConstant.SCORE_MASTERED,
                10.0,
                8000L
        );

        assertTrue(Boolean.TRUE.equals(record.getIsMastered()));
        assertTrue(record.getNextReview() > System.currentTimeMillis());
    }

    @Test
    void fetchPanicQuestionsShouldFallbackToDifficultyOneWhenHighDifficultyPoolIsEmpty() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);

        Chapter chapter = new Chapter();
        chapter.setId(11L);
        chapter.setWeight(100.0);
        when(chapterMapper.selectChapterList(2L)).thenReturn(CompatUtils.listOf(chapter));
        when(questionMapper.findRandomByChapterInScope(
                eq(2L),
                eq(11L),
                eq(CompatUtils.listOf(99L)),
                argThat(scopeIds -> scopeIds != null && scopeIds.size() == 2 && scopeIds.containsAll(CompatUtils.listOf(10L, 20L))),
                eq(2),
                eq(3),
                eq(2)))
                .thenReturn(CompatUtils.<Long>listOf());
        when(questionMapper.findRandomByChapterInScope(
                eq(2L),
                eq(11L),
                eq(CompatUtils.listOf(99L)),
                argThat(scopeIds -> scopeIds != null && scopeIds.size() == 2 && scopeIds.containsAll(CompatUtils.listOf(10L, 20L))),
                eq(1),
                eq(1),
                eq(2)))
                .thenReturn(CompatUtils.listOf(10L));

        StudyServiceImpl service = new StudyServiceImpl(
                questionMapper,
                null,
                chapterMapper,
                null,
                null,
                null,
                null,
                createProperties(),
                null,
                null
        );

        @SuppressWarnings("unchecked")
        List<Long> ids = (List<Long>) ReflectionTestUtils.invokeMethod(
                service,
                "fetchPanicQuestions",
                2L,
                CompatUtils.listOf(99L),
                2,
                CompatUtils.setOf(10L, 20L)
        );

        assertEquals(CompatUtils.listOf(10L), ids);
    }

    private StudyAlgorithmProperties createProperties() {
        StudyAlgorithmProperties properties = new StudyAlgorithmProperties();
        properties.getSpacedRepetition().setBaseMultiplier(1.2);
        properties.getSpacedRepetition().setMultiplierMin(0.9);
        properties.getSpacedRepetition().setMultiplierMax(1.5);
        properties.getSpacedRepetition().setDurationFastMs(10000);
        properties.getSpacedRepetition().setDurationSlowMs(60000);
        return properties;
    }
}
