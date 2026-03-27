package com.ruoyi.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.system.domain.UserRecord;
import com.ruoyi.system.mapper.UserRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:iiqe_api_study_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ApiStudyIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRecordMapper userRecordMapper;

    @MockBean
    private StringRedisTemplate stringRedisTemplate;

    @MockBean
    private ValueOperations<String, String> valueOperations;

    @MockBean
    private SetOperations<String, String> setOperations;

    private Map<String, String> redisValues;
    private Map<String, Set<String>> redisSets;

    @BeforeEach
    void setUpRedisStubs() {
        redisValues = new ConcurrentHashMap<>();
        redisSets = new ConcurrentHashMap<>();

        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);

        when(valueOperations.get(anyString())).thenAnswer(invocation ->
                redisValues.get(invocation.getArgument(0, String.class)));

        when(valueOperations.increment(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            long next = Long.parseLong(redisValues.getOrDefault(key, "0")) + 1;
            redisValues.put(key, String.valueOf(next));
            return next;
        });

        when(valueOperations.decrement(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            long next = Long.parseLong(redisValues.getOrDefault(key, "0")) - 1;
            redisValues.put(key, String.valueOf(next));
            return next;
        });

        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            String value = invocation.getArgument(1, String.class);
            if (redisValues.containsKey(key)) {
                return false;
            }
            redisValues.put(key, value);
            return true;
        });

        when(setOperations.members(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            Set<String> members = redisSets.get(key);
            if (members == null) {
                return Collections.emptySet();
            }
            return new LinkedHashSet<>(members);
        });

        when(setOperations.add(anyString(), ArgumentMatchers.<String[]>any())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            Object rawValues = invocation.getArgument(1);
            String[] values;
            if (rawValues instanceof String[]) {
                values = (String[]) rawValues;
            } else if (rawValues instanceof String) {
                values = new String[]{(String) rawValues};
            } else {
                values = new String[0];
            }
            Set<String> members = redisSets.computeIfAbsent(key, ignored -> new LinkedHashSet<>());
            long added = 0;
            for (String value : values) {
                if (members.add(value)) {
                    added++;
                }
            }
            return added;
        });

        when(stringRedisTemplate.delete(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            boolean removed = redisValues.remove(key) != null;
            removed = redisSets.remove(key) != null || removed;
            return removed;
        });

        when(stringRedisTemplate.expire(anyString(), any(Duration.class))).thenReturn(true);
        when(stringRedisTemplate.expire(anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
    }

    @Test
    void questionsBatchShouldReturnRealStudyQuestionsWithValidHeaders() throws Exception {
        String userId = "1";
        String timestamp = String.valueOf(System.currentTimeMillis());

        mockMvc.perform(get("/api/questions/batch")
                        .param("courseId", "1")
                        .param("limit", "3")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", sign(userId, timestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.length()").value(lessThanOrEqualTo(3)))
                .andExpect(jsonPath("$.data[*].subjectId", everyItem(is(1))))
                .andExpect(jsonPath("$.data[0].userState", notNullValue()));
    }

    @Test
    void studySubmitShouldPersistRecordAndReturnStudyResult() throws Exception {
        Long userId = 1L;
        Long subjectId = 1L;
        Long questionId = 2L;
        String timestamp = String.valueOf(System.currentTimeMillis());

        UserRecord before = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, questionId);
        assertNull(before);

        Map<String, Object> payload = new HashMap<>();
        payload.put("questionId", questionId);
        payload.put("subjectId", subjectId);
        payload.put("score", 1);
        payload.put("duration", 15000);
        payload.put("timestamp", System.currentTimeMillis());
        payload.put("userAnswer", "B");
        payload.put("clientSubmitId", "it:" + userId + ":" + subjectId + ":" + questionId + ":" + timestamp);

        mockMvc.perform(post("/api/study/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload))
                        .header("X-User-Id", String.valueOf(userId))
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", sign(String.valueOf(userId), timestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.isFirstAttempt").value(true))
                .andExpect(jsonPath("$.data.cheated").value(false))
                .andExpect(jsonPath("$.data.nextReview").value(notNullValue()))
                .andExpect(jsonPath("$.data.intervalDays").value(notNullValue()))
                .andExpect(jsonPath("$.data.remainingQuota").value(Integer.MAX_VALUE));

        UserRecord after = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, questionId);
        assertNotNull(after);
        assertEquals(userId, after.getUserId());
        assertEquals(subjectId, after.getSubjectId());
        assertEquals(questionId, after.getQuestionId());
        assertEquals("B", after.getUserAnswer());
        assertEquals(Boolean.TRUE, after.getIsCorrect());
        assertFalse(Boolean.TRUE.equals(after.getIsMastered()));
        assertNotNull(after.getIntervalDays());
        assertNotNull(after.getNextReview());
    }

        @Test
        void studyBatchShouldValidateSubjectAndUndoShouldRejectMissingQuestionId() throws Exception {
                String userId = "1";

                String batchTimestamp = String.valueOf(System.currentTimeMillis());
                mockMvc.perform(post("/api/study/batch")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{}")
                                                .header("X-User-Id", userId)
                                                .header("X-Timestamp", batchTimestamp)
                                                .header("X-Signature", sign(userId, batchTimestamp)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.code").value(400))
                                .andExpect(jsonPath("$.msg").value("科目ID不能为空"));

                String undoTimestamp = String.valueOf(System.currentTimeMillis());
                mockMvc.perform(post("/api/study/undo")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{}")
                                                .header("X-User-Id", userId)
                                                .header("X-Timestamp", undoTimestamp)
                                                .header("X-Signature", sign(userId, undoTimestamp)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.code").value(400))
                                .andExpect(jsonPath("$.msg").value("questionId 不能为空"));
        }

        @Test
        void studySubmitBatchShouldCountSuccessAndSkippedItems() throws Exception {
                Long userId = 1L;
                Long subjectId = 1L;
                Long questionId = 3L;
                String timestamp = String.valueOf(System.currentTimeMillis());

                String payload = "["
                                + "{\"questionId\":3,\"subjectId\":1,\"score\":2,\"duration\":8000,\"timestamp\":1710000000000,\"userAnswer\":\"A\",\"clientSubmitId\":\"batch:1:1:3:1710000000000\"},"
                                + "{\"questionId\":4,\"score\":1,\"duration\":5000,\"timestamp\":1710000001000,\"userAnswer\":\"C\",\"clientSubmitId\":\"batch:1:missing-subject\"}"
                                + "]";

                mockMvc.perform(post("/api/study/submitBatch")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(payload)
                                                .header("X-User-Id", String.valueOf(userId))
                                                .header("X-Timestamp", timestamp)
                                                .header("X-Signature", sign(String.valueOf(userId), timestamp)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.code").value(200))
                                .andExpect(jsonPath("$.data.success").value(1))
                                .andExpect(jsonPath("$.data.skipped").value(1));

                UserRecord after = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, questionId);
                assertNotNull(after);
                assertEquals("A", after.getUserAnswer());
                assertEquals(subjectId, after.getSubjectId());
        }

    private String sign(String userId, String timestamp) throws Exception {
        String payload = userId + ":" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    private String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
