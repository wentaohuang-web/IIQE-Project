package com.ruoyi.system.service.impl;

import com.ruoyi.framework.config.StudyAlgorithmProperties;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ScopeServiceImplTest {

    @Test
    void resolveScopeTtlHoursShouldUseDaysLeftPlusExtraDays() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);

        StudyAlgorithmProperties properties = new StudyAlgorithmProperties();
        properties.getScope().setFallbackTtlHours(24);
        properties.getScope().setExtraTtlDays(3);

        UserLearning learning = new UserLearning();
        learning.setExamDate(LocalDate.now().plusDays(10).toString());
        when(userLearningMapper.selectByUserAndSubject(1L, 2L)).thenReturn(learning);

        ScopeServiceImpl service = new ScopeServiceImpl(
                questionMapper,
                userRecordMapper,
                chapterMapper,
                userLearningMapper,
                properties,
                stringRedisTemplate
        );

        long ttlHours = service.resolveScopeTtlHours(1L, 2L);

        assertEquals(TimeUnit.DAYS.toHours(13), ttlHours);
    }

    @Test
    void resolveScopeTtlHoursShouldFallbackWhenExamDateMissing() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);

        StudyAlgorithmProperties properties = new StudyAlgorithmProperties();
        properties.getScope().setFallbackTtlHours(24);
        properties.getScope().setExtraTtlDays(3);

        when(userLearningMapper.selectByUserAndSubject(1L, 2L)).thenReturn(null);

        ScopeServiceImpl service = new ScopeServiceImpl(
                questionMapper,
                userRecordMapper,
                chapterMapper,
                userLearningMapper,
                properties,
                stringRedisTemplate
        );

        long ttlHours = service.resolveScopeTtlHours(1L, 2L);

        assertEquals(24, ttlHours);
    }

    @Test
    void resolveScopeTtlHoursShouldFallbackWhenExamDateExpired() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);

        StudyAlgorithmProperties properties = new StudyAlgorithmProperties();
        properties.getScope().setFallbackTtlHours(36);
        properties.getScope().setExtraTtlDays(3);

        UserLearning learning = new UserLearning();
        learning.setExamDate(LocalDate.now().minusDays(1).toString());
        when(userLearningMapper.selectByUserAndSubject(1L, 2L)).thenReturn(learning);

        ScopeServiceImpl service = new ScopeServiceImpl(
                questionMapper,
                userRecordMapper,
                chapterMapper,
                userLearningMapper,
                properties,
                stringRedisTemplate
        );

        long ttlHours = service.resolveScopeTtlHours(1L, 2L);

        assertEquals(36, ttlHours);
    }
}
