package com.ruoyi.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.util.CompatUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_report_favorites_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ReportAndFavoritesIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void diagnosticShouldAggregateOverviewTrendPoolStatusAndActivity() throws Exception {
        long userId = 1L;
        long subjectId = 1L;
        String submitTimestamp = String.valueOf(System.currentTimeMillis());

        Map<String, Object> submitPayload = new HashMap<>();
        submitPayload.put("subjectId", subjectId);
        submitPayload.put("paperId", "report-it-" + submitTimestamp);
        submitPayload.put("durationSeconds", 1800);
        submitPayload.put("answers", CompatUtils.listOf(
                answer(1L, "B", 1, 8000),
                answer(3L, "A", 0, 6000)
        ));

        mockMvc.perform(post("/api/exam/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submitPayload))
                        .header("X-User-Id", String.valueOf(userId))
                        .header("X-Timestamp", submitTimestamp)
                        .header("X-Signature", sign(String.valueOf(userId), submitTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        String reportTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/report/diagnostic")
                        .param("subjectId", String.valueOf(subjectId))
                        .header("X-User-Id", String.valueOf(userId))
                        .header("X-Timestamp", reportTimestamp)
                        .header("X-Signature", sign(String.valueOf(userId), reportTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.overview.predictedScore").value(notNullValue()))
                .andExpect(jsonPath("$.data.overview.bestMockScore").value(greaterThanOrEqualTo(68.0)))
                .andExpect(jsonPath("$.data.chapterStats.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.weakPoints.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.examHistory.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.poolStatus.doneCount").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.data.activity", hasSize(30)))
                .andExpect(jsonPath("$.data.activity[0]", hasKey("date")))
                .andExpect(jsonPath("$.data.activity[0]", hasKey("newCount")))
                .andExpect(jsonPath("$.data.activity[0]", hasKey("reviewCount")));
    }

    @Test
    void favoritesToggleAndListShouldSupportJsonBodyAndReturnQuestionDetails() throws Exception {
        String userId = "1";
        String addTimestamp = String.valueOf(System.currentTimeMillis());
        String questionId = "1";

        mockMvc.perform(post("/api/favorites/toggle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":" + questionId + "}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", addTimestamp)
                        .header("X-Signature", sign(userId, addTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("操作成功"))
                .andExpect(jsonPath("$.data").value("已收藏"));

        String listTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/favorites/list")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", listTimestamp)
                        .header("X-Signature", sign(userId, listTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].content").value(notNullValue()))
                .andExpect(jsonPath("$.data[0].answer").value("B"))
                .andExpect(jsonPath("$.data[0].subjectId").value(1))
                .andExpect(jsonPath("$.data[0].favorite_time").value(notNullValue()));

        String removeTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/api/favorites/toggle")
                        .param("questionId", questionId)
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", removeTimestamp)
                        .header("X-Signature", sign(userId, removeTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("操作成功"))
                .andExpect(jsonPath("$.data").value("已取消收藏"));

        String emptyListTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/favorites/list")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", emptyListTimestamp)
                        .header("X-Signature", sign(userId, emptyListTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void diagnosticShouldRejectInvalidSignature() throws Exception {
        String userId = "1";
        String timestamp = String.valueOf(System.currentTimeMillis());

        mockMvc.perform(get("/api/report/diagnostic")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", "bad-signature"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is(401)))
                .andExpect(jsonPath("$.msg", is("签名验证失败")));
    }

        @Test
        void diagnosticShouldSupportReadonlyTutorViewForTargetUser() throws Exception {
                String userId = "2";

                String selfTimestamp = String.valueOf(System.currentTimeMillis());
                mockMvc.perform(get("/api/report/diagnostic")
                                                .param("subjectId", "1")
                                                .header("X-User-Id", userId)
                                                .header("X-Timestamp", selfTimestamp)
                                                .header("X-Signature", sign(userId, selfTimestamp)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.code").value(200))
                                .andExpect(jsonPath("$.data.poolStatus.doneCount").value(0))
                                .andExpect(jsonPath("$.data.chapterStats.length()").value(0))
                                .andExpect(jsonPath("$.data.weakPoints.length()").value(0));

                String tutorTimestamp = String.valueOf(System.currentTimeMillis());
                mockMvc.perform(get("/api/report/diagnostic")
                                                .param("subjectId", "1")
                                                .param("userId", "1")
                                                .header("X-User-Id", userId)
                                                .header("X-Timestamp", tutorTimestamp)
                                                .header("X-Signature", sign(userId, tutorTimestamp)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.code").value(200))
                                .andExpect(jsonPath("$.data.overview.examDate").value("2026-06-01"))
                                .andExpect(jsonPath("$.data.poolStatus.doneCount").value(2))
                                .andExpect(jsonPath("$.data.chapterStats.length()").value(greaterThan(0)))
                                .andExpect(jsonPath("$.data.weakPoints.length()").value(greaterThan(0)));
        }

    private Map<String, Object> answer(Long questionId, String userAnswer, int score, int durationMs) {
        Map<String, Object> item = new HashMap<>();
        item.put("questionId", questionId);
        item.put("userAnswer", userAnswer);
        item.put("score", score);
        item.put("durationMs", durationMs);
        return item;
    }

    private String sign(String userId, String timestamp) throws Exception {
        String payload = userId + ":" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                return CompatUtils.toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
