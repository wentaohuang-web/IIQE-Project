package com.ruoyi.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.system.domain.ExamRecord;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.domain.UserRecord;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.mapper.ExamRecordMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.impl.ExamServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_exam_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ExamControllerIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRecordMapper userRecordMapper;

    @Autowired
    private UserLearningMapper userLearningMapper;

    @Autowired
    private ExamRecordMapper examRecordMapper;
    @Autowired
    private ExamServiceImpl examService;

    @MockBean
    private StringRedisTemplate stringRedisTemplate;

    @MockBean
    private ValueOperations<String, String> valueOperations;

    private Map<String, String> redisValues;

    @BeforeEach
    void setUpRedisStubs() {
        redisValues = new ConcurrentHashMap<>();
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenAnswer(invocation ->
                redisValues.get(invocation.getArgument(0, String.class)));
        doAnswer(invocation -> {
            redisValues.put(invocation.getArgument(0, String.class), invocation.getArgument(1, String.class));
            return null;
        }).when(valueOperations).set(anyString(), anyString(), anyLong(), ArgumentMatchers.any(TimeUnit.class));
        when(stringRedisTemplate.delete(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            return redisValues.remove(key) != null;
        });
    }

    @Test
    @Order(1)
    void generatePaperShouldReturnQuestionsAndExamConfig() throws Exception {
        Long userId = 1L;
        String timestamp = String.valueOf(System.currentTimeMillis());

        mockMvc.perform(get("/api/exam/paper")
                        .param("courseId", "1")
                        .header("X-User-Id", String.valueOf(userId))
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", sign(String.valueOf(userId), timestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.questions.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.durationMinutes").value(120))
                .andExpect(jsonPath("$.data.passScore").value(60))
                .andExpect(jsonPath("$.data.questions[0].subjectId", is(1)));
    }

    @Test
    @Order(2)
    void submitExamShouldInjectWrongAnswersUpdatePredictionAndExposeHistory() throws Exception {
        Long userId = 1L;
        Long subjectId = 1L;
        Long wrongQuestionId = 4L;
        String timestamp = String.valueOf(System.currentTimeMillis());
        String paperId = "exam-it-" + timestamp;

        UserRecord beforeWrongRecord = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, wrongQuestionId);
        assertNull(beforeWrongRecord);

        UserLearning beforeLearning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
        assertNotNull(beforeLearning);
        assertEquals(71.2, beforeLearning.getPredictedScore(), 0.01);
        assertEquals(68.0, beforeLearning.getBestMockScore(), 0.01);

        Map<String, Object> payload = new HashMap<>();
        payload.put("subjectId", subjectId);
        payload.put("paperId", paperId);
        payload.put("durationSeconds", 3600);
        payload.put("answers", buildAnswers());

        mockMvc.perform(post("/api/exam/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload))
                        .header("X-User-Id", String.valueOf(userId))
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", sign(String.valueOf(userId), timestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.examId").value(notNullValue()))
                .andExpect(jsonPath("$.data.score").value(80.0))
                .andExpect(jsonPath("$.data.totalQuestions").value(5))
                .andExpect(jsonPath("$.data.correctCount").value(4))
                .andExpect(jsonPath("$.data.durationSeconds").value(3600))
                .andExpect(jsonPath("$.data.chapterStats.length()").value(greaterThan(0)));

        UserRecord wrongRecord = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, wrongQuestionId);
        assertNotNull(wrongRecord);
        assertEquals("mock", wrongRecord.getMode());
        assertEquals(Boolean.FALSE, wrongRecord.getIsCorrect());
        assertEquals(Integer.valueOf(1), wrongRecord.getLearningStep());
        assertEquals(Integer.valueOf(1), wrongRecord.getLapses());
        assertFalse(Boolean.TRUE.equals(wrongRecord.getIsMastered()));
        assertNotNull(wrongRecord.getNextReview());

        UserLearning afterLearning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
        assertNotNull(afterLearning);
        assertEquals(80.0, afterLearning.getBestMockScore(), 0.01);
        assertEquals(69.2, afterLearning.getPredictedScore(), 0.01);
        assertEquals("warning", afterLearning.getPredictedStatus());

        List<ExamRecord> history = examRecordMapper.selectByUser(userId, subjectId);
        assertFalse(history.isEmpty());
        ExamRecord latest = history.stream()
                .filter(record -> paperId.equals(record.getPaperId()))
                .findFirst()
                .orElse(null);
        assertNotNull(latest);
        assertEquals(80.0, latest.getScore(), 0.01);
        assertEquals(Integer.valueOf(4), latest.getCorrectCount());

        mockMvc.perform(get("/api/exam/history")
                        .param("subjectId", String.valueOf(subjectId))
                        .header("X-User-Id", String.valueOf(userId))
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", sign(String.valueOf(userId), timestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThan(0)));
    }

            @Test
            @Order(3)
            @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
            void resetExamShouldArchiveRecordsClearCachesAndResetLearning() throws Exception {
            Long userId = 1L;
            Long subjectId = 1L;

            redisValues.put("scope:1:1", "1,2,3");
            redisValues.put("score:1:1", "88.8");

            @SuppressWarnings("unchecked")
            Map<String, Deque<List<QuestionVO>>> cache =
                (Map<String, Deque<List<QuestionVO>>>) ReflectionTestUtils.getField(examService, "mockStubsCache");
            assertNotNull(cache);
            QuestionVO stubQuestion = new QuestionVO();
            stubQuestion.setId(501L);
            stubQuestion.setSubjectId(subjectId);
            cache.put("1:1", new ArrayDeque<List<QuestionVO>>(CompatUtils.listOf(CompatUtils.listOf(stubQuestion))));

            String submitTimestamp = String.valueOf(System.currentTimeMillis());
            Map<String, Object> submitPayload = new HashMap<>();
            submitPayload.put("subjectId", subjectId);
            submitPayload.put("paperId", "reset-it-" + submitTimestamp);
            submitPayload.put("durationSeconds", 1800);
            submitPayload.put("answers", buildAnswers());

            mockMvc.perform(post("/api/exam/submit")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(submitPayload))
                    .header("X-User-Id", String.valueOf(userId))
                    .header("X-Timestamp", submitTimestamp)
                    .header("X-Signature", sign(String.valueOf(userId), submitTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

            assertEquals(0, userRecordMapper.countArchivedRecords(userId, subjectId));
            assertFalse(userRecordMapper.selectDoneQuestionIds(userId, subjectId).isEmpty());
            assertFalse(examRecordMapper.selectByUser(userId, subjectId).isEmpty());
            assertTrue(redisValues.containsKey("scope:1:1"));
            assertTrue(redisValues.containsKey("score:1:1"));
            assertFalse(cache.get("1:1").isEmpty());

            String resetTimestamp = String.valueOf(System.currentTimeMillis() + 1);
            mockMvc.perform(post("/api/exam/reset")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"courseId\":1}")
                    .header("X-User-Id", String.valueOf(userId))
                    .header("X-Timestamp", resetTimestamp)
                    .header("X-Signature", sign(String.valueOf(userId), resetTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("考试已重置，可开启新一轮备考"));

            assertEquals(3, userRecordMapper.countArchivedRecords(userId, subjectId));
            assertTrue(userRecordMapper.selectDoneQuestionIds(userId, subjectId).isEmpty());
            assertTrue(examRecordMapper.selectByUser(userId, subjectId).isEmpty());

            UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
            assertNotNull(learning);
            assertEquals(0.0, learning.getProgressRate(), 0.01);
            assertEquals(0.0, learning.getPredictedScore(), 0.01);
            assertEquals("risk", learning.getPredictedStatus());
            assertEquals(0.0, learning.getBestMockScore(), 0.01);

            assertFalse(redisValues.containsKey("scope:1:1"));
            assertFalse(redisValues.containsKey("score:1:1"));
            assertFalse(cache.containsKey("1:1"));
            assertNull(userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, 1L));
            assertNull(userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, 3L));
            assertNull(userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, 4L));
            }

    private List<Map<String, Object>> buildAnswers() {
        List<Map<String, Object>> answers = new ArrayList<>();
        answers.add(answer(1L, "B", true, 12000L));
        answers.add(answer(2L, "B", true, 11000L));
        answers.add(answer(3L, "C", true, 13000L));
        answers.add(answer(4L, "A", false, 9000L));
        answers.add(answer(5L, "A", true, 10000L));
        return answers;
    }

    private Map<String, Object> answer(Long questionId, String userAnswer, boolean isCorrect, long durationMs) {
        Map<String, Object> answer = new HashMap<>();
        answer.put("questionId", questionId);
        answer.put("userAnswer", userAnswer);
        answer.put("isCorrect", isCorrect);
        answer.put("durationMs", durationMs);
        return answer;
    }

    private String sign(String userId, String timestamp) throws Exception {
        String payload = userId + ":" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return CompatUtils.toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}