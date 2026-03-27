package com.ruoyi.system.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.Subject;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.domain.UserRecord;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.domain.dto.ExamSubmitDTO;
import com.ruoyi.system.domain.vo.ExamResultVO;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.ExamRecordMapper;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.SubjectMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.IPredictionService;
import com.ruoyi.system.service.IScopeService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExamServiceImplTest {

    @Test
    void generateMockExamShouldConsumePreheatedStubFirst() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        SubjectMapper subjectMapper = mock(SubjectMapper.class);
        ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        IPredictionService predictionService = mock(IPredictionService.class);
        IScopeService scopeService = mock(IScopeService.class);

        ExamServiceImpl service = new ExamServiceImpl(
                questionMapper,
                chapterMapper,
                subjectMapper,
                examRecordMapper,
                userRecordMapper,
                new ObjectMapper(),
                userLearningMapper,
                predictionService,
                scopeService
        );

        QuestionVO stubQuestion = new QuestionVO();
        stubQuestion.setId(999L);
        stubQuestion.setSubjectId(2L);
        @SuppressWarnings("unchecked")
        Map<String, Deque<List<QuestionVO>>> cache =
                (Map<String, Deque<List<QuestionVO>>>) ReflectionTestUtils.getField(service, "mockStubsCache");
        assertNotNull(cache);
        cache.put("1:2", new ArrayDeque<List<QuestionVO>>(CompatUtils.listOf(CompatUtils.listOf(stubQuestion))));

        List<QuestionVO> result = service.generateMockExam(1L, 2L);

        assertEquals(1, result.size());
        assertEquals(999L, result.get(0).getId());
        assertTrue(cache.get("1:2").isEmpty());
        verify(subjectMapper, never()).selectSubjectById(2L);
    }

    @Test
    void submitExamShouldPersistResultAndInjectWrongAnswers() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        SubjectMapper subjectMapper = mock(SubjectMapper.class);
        ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        IPredictionService predictionService = mock(IPredictionService.class);
        IScopeService scopeService = mock(IScopeService.class);

        Subject subject = new Subject();
        subject.setId(2L);
        subject.setMockTotalQuestions(100);
        when(subjectMapper.selectSubjectById(2L)).thenReturn(subject);
        when(examRecordMapper.existsByPaperId("paper-1")).thenReturn(false);

        Question q1 = new Question();
        q1.setId(100L);
        q1.setChapterId(11L);
        q1.setCourseId(2L);
        Question q2 = new Question();
        q2.setId(200L);
        q2.setChapterId(22L);
        q2.setCourseId(2L);
        when(questionMapper.selectQuestionsByIds(CompatUtils.listOf(100L, 200L))).thenReturn(CompatUtils.listOf(q1, q2));
        when(userRecordMapper.selectByUserAndSubjectAndQuestion(1L, 2L, 200L)).thenReturn(null);

        Chapter ch1 = new Chapter();
        ch1.setId(11L);
        ch1.setName("第一章");
        Chapter ch2 = new Chapter();
        ch2.setId(22L);
        ch2.setName("第二章");
        when(chapterMapper.selectChapterList(2L)).thenReturn(CompatUtils.listOf(ch1, ch2));

        doAnswer(invocation -> {
            Object arg = invocation.getArgument(0);
            ((com.ruoyi.system.domain.ExamRecord) arg).setId(99L);
            return 1;
        }).when(examRecordMapper).insertExamRecord(org.mockito.ArgumentMatchers.any());

        ExamServiceImpl service = new ExamServiceImpl(
                questionMapper,
                chapterMapper,
                subjectMapper,
                examRecordMapper,
                userRecordMapper,
                new ObjectMapper(),
                userLearningMapper,
                predictionService,
                scopeService
        );

        ExamSubmitDTO dto = new ExamSubmitDTO();
        dto.setSubjectId(2L);
        dto.setPaperId("paper-1");
        dto.setDurationSeconds(1200);

        ExamSubmitDTO.ExamAnswerItem item1 = new ExamSubmitDTO.ExamAnswerItem();
        item1.setQuestionId(100L);
        item1.setUserAnswer("A");
        item1.setIsCorrect(true);
        item1.setDurationMs(5000L);

        ExamSubmitDTO.ExamAnswerItem item2 = new ExamSubmitDTO.ExamAnswerItem();
        item2.setQuestionId(200L);
        item2.setUserAnswer("B");
        item2.setIsCorrect(false);
        item2.setDurationMs(6500L);

        dto.setAnswers(CompatUtils.listOf(item1, item2));

        ExamResultVO result = service.submitExam(1L, dto);

        assertEquals(99L, result.getExamId());
        assertEquals(50.0, result.getScore());
        assertEquals(2, result.getTotalQuestions());
        assertEquals(1, result.getCorrectCount());
        assertEquals(2, result.getChapterStats().size());
        verify(userLearningMapper).updateBestMockScore(1L, 2L, 50.0);
        verify(predictionService).updatePrediction(1L, 2L);
        verify(userRecordMapper).insertRecord(org.mockito.ArgumentMatchers.any(UserRecord.class));
    }

    @Test
    void submitExamShouldRejectDuplicatePaperId() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        SubjectMapper subjectMapper = mock(SubjectMapper.class);
        ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        IPredictionService predictionService = mock(IPredictionService.class);
        IScopeService scopeService = mock(IScopeService.class);

        when(examRecordMapper.existsByPaperId("paper-dup")).thenReturn(true);

        ExamServiceImpl service = new ExamServiceImpl(
                questionMapper,
                chapterMapper,
                subjectMapper,
                examRecordMapper,
                userRecordMapper,
                new ObjectMapper(),
                userLearningMapper,
                predictionService,
                scopeService
        );

        ExamSubmitDTO dto = new ExamSubmitDTO();
        dto.setSubjectId(2L);
        dto.setPaperId("paper-dup");
        dto.setDurationSeconds(60);
        dto.setAnswers(CompatUtils.<ExamSubmitDTO.ExamAnswerItem>listOf());

        assertThrows(IllegalStateException.class, () -> service.submitExam(1L, dto));
    }

    @Test
    void injectWrongToStudyFlowShouldInsertCorrectionRecordWhenNotExists() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        SubjectMapper subjectMapper = mock(SubjectMapper.class);
        ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        IPredictionService predictionService = mock(IPredictionService.class);
        IScopeService scopeService = mock(IScopeService.class);

        when(userRecordMapper.selectByUserAndSubjectAndQuestion(1L, 2L, 100L)).thenReturn(null);

        ExamServiceImpl service = new ExamServiceImpl(
                questionMapper,
                chapterMapper,
                subjectMapper,
                examRecordMapper,
                userRecordMapper,
                new ObjectMapper(),
                userLearningMapper,
                predictionService,
                scopeService
        );

        Question question = new Question();
        question.setId(100L);
        question.setChapterId(11L);
        question.setCourseId(22L);

        ExamSubmitDTO.ExamAnswerItem item = new ExamSubmitDTO.ExamAnswerItem();
        item.setQuestionId(100L);
        item.setUserAnswer("A");
        item.setDurationMs(4500L);
        item.setIsCorrect(false);

        ReflectionTestUtils.invokeMethod(service, "injectWrongToStudyFlow", 1L, 2L, item, CompatUtils.mapOf(100L, question));

        ArgumentCaptor<UserRecord> captor = ArgumentCaptor.forClass(UserRecord.class);
        verify(userRecordMapper).insertRecord(captor.capture());
        UserRecord record = captor.getValue();
        assertEquals(1L, record.getUserId());
        assertEquals(2L, record.getSubjectId());
        assertEquals(11L, record.getChapterId());
        assertEquals(22L, record.getCourseId());
        assertEquals(1, record.getLearningStep());
        assertEquals(1, record.getLapses());
        assertEquals("mock", record.getMode());
    }

    @Test
    void injectWrongToStudyFlowShouldUpdateExistingRecordIntoCorrectionQueue() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        SubjectMapper subjectMapper = mock(SubjectMapper.class);
        ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        IPredictionService predictionService = mock(IPredictionService.class);
        IScopeService scopeService = mock(IScopeService.class);

        UserRecord existing = new UserRecord();
        existing.setUserId(1L);
        existing.setSubjectId(2L);
        existing.setQuestionId(100L);
        existing.setLapses(2);
        existing.setLearningStep(0);
        existing.setIsMastered(true);
        when(userRecordMapper.selectByUserAndSubjectAndQuestion(1L, 2L, 100L)).thenReturn(existing);

        ExamServiceImpl service = new ExamServiceImpl(
                questionMapper,
                chapterMapper,
                subjectMapper,
                examRecordMapper,
                userRecordMapper,
                new ObjectMapper(),
                userLearningMapper,
                predictionService,
                scopeService
        );

        ExamSubmitDTO.ExamAnswerItem item = new ExamSubmitDTO.ExamAnswerItem();
        item.setQuestionId(100L);
        item.setUserAnswer("B");
        item.setDurationMs(6000L);
        item.setIsCorrect(false);

        ReflectionTestUtils.invokeMethod(service, "injectWrongToStudyFlow", 1L, 2L, item, CompatUtils.mapOf());

        ArgumentCaptor<UserRecord> captor = ArgumentCaptor.forClass(UserRecord.class);
        verify(userRecordMapper).updateRecord(captor.capture());
        UserRecord record = captor.getValue();
        assertEquals(3, record.getLapses());
        assertEquals(1, record.getLearningStep());
        assertEquals(false, record.getIsMastered());
        assertEquals(1.0 / (24 * 60), record.getIntervalDays());
    }

    @Test
    void preheatMockStubsShouldPopulateThreeStubPapersForEligiblePair() {
        QuestionMapper questionMapper = mock(QuestionMapper.class);
        ChapterMapper chapterMapper = mock(ChapterMapper.class);
        SubjectMapper subjectMapper = mock(SubjectMapper.class);
        ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
        UserRecordMapper userRecordMapper = mock(UserRecordMapper.class);
        UserLearningMapper userLearningMapper = mock(UserLearningMapper.class);
        IPredictionService predictionService = mock(IPredictionService.class);
        IScopeService scopeService = mock(IScopeService.class);

        Subject subject = new Subject();
        subject.setId(2L);
        subject.setMockTotalQuestions(2);
        when(subjectMapper.selectSubjectById(2L)).thenReturn(subject);

        Chapter chapter = new Chapter();
        chapter.setId(11L);
        chapter.setWeight(100.0);
        when(chapterMapper.selectChapterList(2L)).thenReturn(CompatUtils.listOf(chapter));
        when(userLearningMapper.selectUserSubjectPairsForPreheat(200)).thenReturn(CompatUtils.listOf(CompatUtils.mapOf("userId", 1L, "subjectId", 2L)));
        when(userRecordMapper.selectDoneQuestionIds(1L, 2L)).thenReturn(CompatUtils.<Long>listOf());

        when(questionMapper.findRandomForMock(2L, 11L, CompatUtils.<Long>listOf(), 2)).thenReturn(CompatUtils.listOf(101L, 102L));
        when(questionMapper.selectQuestionsByIds(CompatUtils.listOf(101L, 102L))).thenAnswer(invocation -> {
            Question q1 = new Question();
            q1.setId(101L);
            q1.setCourseId(2L);
            q1.setSubjectId(2L);
            q1.setChapterId(11L);
            q1.setContent("Q1");
            Question q2 = new Question();
            q2.setId(102L);
            q2.setCourseId(2L);
            q2.setSubjectId(2L);
            q2.setChapterId(11L);
            q2.setContent("Q2");
            return new ArrayList<Question>(CompatUtils.listOf(q1, q2));
        });

        ExamServiceImpl service = new ExamServiceImpl(
                questionMapper,
                chapterMapper,
                subjectMapper,
                examRecordMapper,
                userRecordMapper,
                new ObjectMapper(),
                userLearningMapper,
                predictionService,
                scopeService
        );

        service.preheatMockStubs();

        @SuppressWarnings("unchecked")
        Map<String, Deque<List<QuestionVO>>> cache =
                (Map<String, Deque<List<QuestionVO>>>) ReflectionTestUtils.getField(service, "mockStubsCache");
        assertNotNull(cache);
        Deque<List<QuestionVO>> queue = cache.get("1:2");
        assertNotNull(queue);
        assertEquals(3, queue.size());
        assertFalse(queue.peekFirst().isEmpty());
        assertEquals(2, queue.peekFirst().size());
    }
}
