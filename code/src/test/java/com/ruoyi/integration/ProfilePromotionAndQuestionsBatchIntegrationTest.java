package com.ruoyi.integration;

import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.system.service.IStudyLimitService;
import com.ruoyi.system.service.IStudyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_profile_promotion_batch_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ProfilePromotionAndQuestionsBatchIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IStudyLimitService studyLimitService;

    @MockBean
    private IStudyService studyService;

    @BeforeEach
    void setUp() {
        when(studyLimitService.checkDailyLimit(ArgumentMatchers.anyLong())).thenReturn(true);
        when(studyService.getQuestionsByIds(ArgumentMatchers.anyLong(), ArgumentMatchers.anyList()))
                                .thenReturn(CompatUtils.listOf(buildQuestion(901L, 1L, "只读题单返回题目")));
    }

    @Test
    void profileEndpointsShouldExposeSummaryStatsWeakPointsAndDashboard() throws Exception {
        String userId = "1";

        String summaryTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/summary")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", summaryTimestamp)
                        .header("X-Signature", sign(userId, summaryTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.examDate").value("2026-06-01"))
                .andExpect(jsonPath("$.data.predictedScore").value(notNullValue()))
                .andExpect(jsonPath("$.data.bestMockScore").value(68.0));

        String chapterTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/chapter-stats")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", chapterTimestamp)
                        .header("X-Signature", sign(userId, chapterTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data[0]", hasKey("correctRate")));

        String weakTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/weak-points")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", weakTimestamp)
                        .header("X-Signature", sign(userId, weakTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data[0].chapterId").value(2))
                .andExpect(jsonPath("$.data[0].correctRate").value(0.0));

        String dashboardTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/course-dashboard")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", dashboardTimestamp)
                        .header("X-Signature", sign(userId, dashboardTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.predictedStatus").value(notNullValue()))
                .andExpect(jsonPath("$.data.doneCount").value(2))
                .andExpect(jsonPath("$.data.masteredCount").value(0));
    }

    @Test
    void refreshPredictionShouldReturnRefreshedScore() throws Exception {
        String userId = "1";
        String timestamp = String.valueOf(System.currentTimeMillis());

        mockMvc.perform(post("/api/profile/refresh-prediction")
                        .param("subjectId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", sign(userId, timestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.predictedScore").value(notNullValue()));
    }

    @Test
    void profileEndpointsShouldReturnSafeEmptyPayloadWhenNoLearningDataExists() throws Exception {
        String userId = "1";

        String summaryTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/summary")
                        .param("subjectId", "2")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", summaryTimestamp)
                        .header("X-Signature", sign(userId, summaryTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isMap())
                .andExpect(jsonPath("$.data").isEmpty());

        String chapterTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/chapter-stats")
                        .param("subjectId", "2")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", chapterTimestamp)
                        .header("X-Signature", sign(userId, chapterTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(0)));

        String weakTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/weak-points")
                        .param("subjectId", "2")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", weakTimestamp)
                        .header("X-Signature", sign(userId, weakTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(0)));

        String dashboardTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/profile/course-dashboard")
                        .param("subjectId", "2")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", dashboardTimestamp)
                        .header("X-Signature", sign(userId, dashboardTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.doneCount").value(0))
                .andExpect(jsonPath("$.data.masteredCount").value(0))
                .andExpect(jsonPath("$.data.predictedScore").doesNotExist())
                .andExpect(jsonPath("$.data.bestMockScore").doesNotExist());
    }

    @Test
    void promotionRoutesShouldReturnCompatiblePayloadOnNewAndLegacyPaths() throws Exception {
        String userId = "1";

        String newRouteTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/promotion/share-info")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", newRouteTimestamp)
                        .header("X-Signature", sign(userId, newRouteTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.activities", hasSize(1)))
                .andExpect(jsonPath("$.data.activities[0].id").value(1))
                .andExpect(jsonPath("$.data.activities[0].type").value("invite"))
                .andExpect(jsonPath("$.data.activities[0].status").value("running"))
                .andExpect(jsonPath("$.data.stats.totalCoupons").value(1))
                .andExpect(jsonPath("$.data.stats.usedCount").value(1))
                .andExpect(jsonPath("$.data.totalCoupons").value(1))
                .andExpect(jsonPath("$.data.usedCount").value(1))
                .andExpect(jsonPath("$.data.myCoupons", hasSize(1)))
                .andExpect(jsonPath("$.data.myCoupons[0].id").value(1))
                .andExpect(jsonPath("$.data.myCoupons[0].type").value("FREE"))
                .andExpect(jsonPath("$.data.myCoupons[0].value").value("免费"))
                .andExpect(jsonPath("$.data.myCoupons[0].desc").value("分享好友下单可用"))
                .andExpect(jsonPath("$.data.myCoupons[0].expiry").value("2026-02-20"))
                .andExpect(jsonPath("$.data.myCoupons[0].code").value("SHARE-1-1"))
                .andExpect(jsonPath("$.data.coupons", hasSize(1)))
                .andExpect(jsonPath("$.data.usedRecords", hasSize(1)))
                .andExpect(jsonPath("$.data.usedRecords[0].id").value(1))
                .andExpect(jsonPath("$.data.usedRecords[0].useTime").value("2026-01-21T09:20:00"))
                .andExpect(jsonPath("$.data.usedRecords[0].couponCode").value("ACT-1-1"));

        String legacyRouteTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/coupon/share_info")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", legacyRouteTimestamp)
                        .header("X-Signature", sign(userId, legacyRouteTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.activities", hasSize(1)))
                .andExpect(jsonPath("$.data.stats.totalCoupons").value(1))
                .andExpect(jsonPath("$.data.stats.usedCount").value(1))
                .andExpect(jsonPath("$.data.myCoupons", hasSize(1)))
                .andExpect(jsonPath("$.data.myCoupons[0].code").value("SHARE-1-1"))
                .andExpect(jsonPath("$.data.usedRecords", hasSize(1)))
                .andExpect(jsonPath("$.data.totalCoupons").value(1));
    }

    @Test
    void questionsBatchShouldReturn204WhenDailyLimitExceeded() throws Exception {
        String userId = "1";
        when(studyLimitService.checkDailyLimit(1L)).thenReturn(false);
        String timestamp = String.valueOf(System.currentTimeMillis());

        mockMvc.perform(get("/api/questions/batch")
                        .param("courseId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", timestamp)
                        .header("X-Signature", sign(userId, timestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(204))
                .andExpect(jsonPath("$.msg").value("体验额度已用尽，升级 VIP 可无限刷题"));
    }

    @Test
    void questionsBatchShouldReturn400WhenSubjectMissingAndShouldSupportStudyListIds() throws Exception {
        String userId = "1";

        String missingParamTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/questions/batch")
                        .param("limit", "2")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", missingParamTimestamp)
                        .header("X-Signature", sign(userId, missingParamTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("courseId 或 subjectId 不能为空"));

        String studyListTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/questions/batch")
                        .param("studyListIds", "901")
                        .param("targetId", "9")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", studyListTimestamp)
                        .header("X-Signature", sign(userId, studyListTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(901))
                .andExpect(jsonPath("$.data[0].subjectId").value(1))
                .andExpect(jsonPath("$.data[0].content").value("只读题单返回题目"));

                verify(studyService).getQuestionsByIds(1L, CompatUtils.listOf(901L));
        verify(studyService, never()).fetchBatch(ArgumentMatchers.anyLong(), ArgumentMatchers.any());
    }

        private Map<String, Object> buildQuestion(Long id, Long subjectId, String content) {
                Map<String, Object> question = new HashMap<>();
                question.put("id", id);
                question.put("subjectId", subjectId);
                question.put("content", content);
                return question;
    }

    private String sign(String userId, String timestamp) throws Exception {
        String payload = userId + ":" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                return CompatUtils.toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
