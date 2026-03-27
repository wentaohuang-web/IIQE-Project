package com.ruoyi.integration;

import com.ruoyi.common.util.CompatUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_study_dashboard_question_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class StudyDashboardAndQuestionEndpointsIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void studyDashboardShouldReturnNestedDataAndRejectMissingSubject() throws Exception {
        String userId = "1";

        String missingTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/study/dashboard")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", missingTimestamp)
                        .header("X-Signature", sign(userId, missingTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("subjectId / courseId / subjectCode 至少传一个"));

        String successTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/study/dashboard")
                        .param("courseId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", successTimestamp)
                        .header("X-Signature", sign(userId, successTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.subject.name").value(notNullValue()))
                .andExpect(jsonPath("$.data.study.totalCount").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.plan.dueCount").value(greaterThan(-1)))
                .andExpect(jsonPath("$.data.prediction.score").value(notNullValue()))
                .andExpect(jsonPath("$.data.prediction.advice").value(notNullValue()));
    }

    @Test
    void questionListShouldSupportCourseAliasAndQuestionReportShouldOffShelfQuestion() throws Exception {
        String userId = "1";

        String missingTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/questions/list")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", missingTimestamp)
                        .header("X-Signature", sign(userId, missingTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("courseId 或 subjectId 不能为空"));

        String listTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/questions/list")
                        .param("courseId", "1")
                        .param("chapterId", "1")
                        .param("page", "1")
                        .param("pageSize", "2")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", listTimestamp)
                        .header("X-Signature", sign(userId, listTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(2))
                .andExpect(jsonPath("$.data.total").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.list[0].id").value(notNullValue()))
                .andExpect(jsonPath("$.data.list[0].userState").value(notNullValue()));

        String reportTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/api/questions/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":1,\"reason\":\"题干表述不够清晰\"}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", reportTimestamp)
                        .header("X-Signature", sign(userId, reportTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("已提交报错，感谢反馈"));

        Integer questionStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM sys_question WHERE id = ?", Integer.class, 1L);
        Integer reportCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_question_report WHERE question_id = ? AND user_id = ? AND type = ?",
                Integer.class, 1L, 1L, "error");

        org.junit.jupiter.api.Assertions.assertEquals(2, questionStatus);
        org.junit.jupiter.api.Assertions.assertNotNull(reportCount);
        org.junit.jupiter.api.Assertions.assertTrue(reportCount > 0);
    }

    private String sign(String userId, String timestamp) throws Exception {
        String payload = userId + ":" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                return CompatUtils.toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
