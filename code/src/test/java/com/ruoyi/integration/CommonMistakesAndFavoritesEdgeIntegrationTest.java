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

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_common_mistakes_favorites_edge_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class CommonMistakesAndFavoritesEdgeIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

        @Autowired
        private JdbcTemplate jdbcTemplate;

    @Test
    void homeAndCourseSubjectsShouldExposeAnonymousCatalogData() throws Exception {
        mockMvc.perform(get("/common/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.courses", hasSize(2)))
                .andExpect(jsonPath("$.data.subjects", hasSize(2)))
                .andExpect(jsonPath("$.data.banner.imgUrl").value(notNullValue()))
                .andExpect(jsonPath("$.data.notice.modalTitle").value("系统公告"))
                .andExpect(jsonPath("$.data.activity.audience").value("LOGGED_ONLY"));

        mockMvc.perform(get("/common/course/subjects")
                        .param("courseId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].courseId").value(1));
    }

    @Test
    void subjectInfoAndChapterEndpointsShouldReturnConfigAndMissingState() throws Exception {
        mockMvc.perform(get("/common/subject/info")
                        .param("subjectId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.mockTotalQuestions").value(100))
                .andExpect(jsonPath("$.data.mockDurationMinutes").value(120));

        mockMvc.perform(get("/common/subject/info")
                        .param("subjectId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.msg").value("科目不存在"));

        mockMvc.perform(get("/common/subject/chapters")
                        .param("subjectId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(4)))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].sortOrder").value(1))
                .andExpect(jsonPath("$.data[1].id").value(2))
                .andExpect(jsonPath("$.data[1].sortOrder").value(2));

        mockMvc.perform(get("/common/subject/info")
                        .param("code", "P1-A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.code").value("P1-A"));
    }

    @Test
    void homeAndSubjectEndpointsShouldHideInactiveCatalogData() throws Exception {
        jdbcTemplate.update("INSERT INTO sys_course(name, code, status) VALUES (?, ?, ?)", "下线课程", "OFF-C", 0);
        jdbcTemplate.update("INSERT INTO sys_subject(course_id, code, name, short_name, cover_url, tags, "
                        + "total_questions, mock_total_questions, mock_duration_minutes, description, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                2L, "OFF-S", "下线科目", "下线", "", "隐藏", 100, 20, 30, null, 0);

        mockMvc.perform(get("/common/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.courses", hasSize(2)))
                .andExpect(jsonPath("$.data.subjects", hasSize(2)));

        mockMvc.perform(get("/common/course/subjects")
                        .param("courseId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(0)));

        mockMvc.perform(get("/common/subject/info")
                        .param("code", "OFF-S"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.msg").value("科目不存在"));
    }

    @Test
    void questionBatchShouldReturnEmptyForMissingIdsAndHideInactiveQuestions() throws Exception {
        jdbcTemplate.update("INSERT INTO sys_question(course_id, subject_id, chapter_id, content, options, answer, analysis, reference, "
                        + "difficulty, min_duration_ms, stats_attempts, stats_errors, status, is_must_do, difficulty_version) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                1L, 1L, 1L, "下线题目", "[{\"label\":\"A\",\"content\":\"选项\"}]", "A", "解析", "第一章",
                1, 1000, 0, 0, 2, 0, "v1");

        mockMvc.perform(post("/common/question/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(0)));

        mockMvc.perform(post("/common/question/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[3,1,6]}") )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(3))
                .andExpect(jsonPath("$.data[1].id").value(1))
                .andExpect(jsonPath("$.data[0].status").value(1))
                .andExpect(jsonPath("$.data[1].status").value(1));
    }

    @Test
    void mistakesShouldRejectMissingSubjectAndSupportCourseAliasPagination() throws Exception {
        String userId = "1";

        String missingParamTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/mistakes/list")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", missingParamTimestamp)
                        .header("X-Signature", sign(userId, missingParamTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("courseId 或 subjectId 不能为空"));

        String firstPageTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/mistakes/list")
                        .param("courseId", "1")
                        .param("page", "1")
                        .param("pageSize", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", firstPageTimestamp)
                        .header("X-Signature", sign(userId, firstPageTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(1))
                .andExpect(jsonPath("$.data.list", hasSize(1)))
                .andExpect(jsonPath("$.data.list[0].id").value(3))
                .andExpect(jsonPath("$.data.list[0].chapter_id").value(2))
                .andExpect(jsonPath("$.data.list[0].error_count").value(2))
                .andExpect(jsonPath("$.data.list[0].is_mastered").value(false));

        String secondPageTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/mistakes/list")
                        .param("subjectId", "1")
                        .param("page", "2")
                        .param("pageSize", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", secondPageTimestamp)
                        .header("X-Signature", sign(userId, secondPageTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.list", hasSize(0)));
    }

        @Test
        void mistakesShouldSupportReadonlyTargetUserView() throws Exception {
                String userId = "2";

                String ownTimestamp = String.valueOf(System.currentTimeMillis());
                mockMvc.perform(get("/api/mistakes/list")
                                                .param("subjectId", "1")
                                                .header("X-User-Id", userId)
                                                .header("X-Timestamp", ownTimestamp)
                                                .header("X-Signature", sign(userId, ownTimestamp)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.code").value(200))
                                .andExpect(jsonPath("$.data.total").value(0))
                                .andExpect(jsonPath("$.data.list", hasSize(0)));

                String readonlyTimestamp = String.valueOf(System.currentTimeMillis());
                mockMvc.perform(get("/api/mistakes/list")
                                                .param("subjectId", "1")
                                                .param("targetUserId", "1")
                                                .header("X-User-Id", userId)
                                                .header("X-Timestamp", readonlyTimestamp)
                                                .header("X-Signature", sign(userId, readonlyTimestamp)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.code").value(200))
                                .andExpect(jsonPath("$.data.total").value(1))
                                .andExpect(jsonPath("$.data.list", hasSize(1)))
                                .andExpect(jsonPath("$.data.list[0].id").value(3))
                                .andExpect(jsonPath("$.data.list[0].error_count").value(2));
        }

    @Test
    void favoritesShouldRejectMissingQuestionIdAndSupportCourseAliasFilter() throws Exception {
        String userId = "1";

        String missingQuestionTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/api/favorites/toggle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", missingQuestionTimestamp)
                        .header("X-Signature", sign(userId, missingQuestionTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("questionId 不能为空"));

        String addTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/api/favorites/toggle")
                        .param("questionId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", addTimestamp)
                        .header("X-Signature", sign(userId, addTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("已收藏"));

        String courseAliasTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/favorites/list")
                        .param("courseId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", courseAliasTimestamp)
                        .header("X-Signature", sign(userId, courseAliasTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].chapter_id").value(1))
                .andExpect(jsonPath("$.data[0].favorite_time").value(notNullValue()));

        String emptyFilterTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(get("/api/favorites/list")
                        .param("courseId", "2")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", emptyFilterTimestamp)
                        .header("X-Signature", sign(userId, emptyFilterTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(0)));

        String removeTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/api/favorites/toggle")
                        .param("questionId", "1")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", removeTimestamp)
                        .header("X-Signature", sign(userId, removeTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("已取消收藏"));
    }

    @Test
    void feedbackRoutesShouldCreateAndListCurrentUserRecords() throws Exception {
        String userId = "1";

        String createTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/common/question/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"页面按钮文案有误\",\"remark\":\"请尽快修复\",\"images\":\"https://img.example.com/a.png,https://img.example.com/b.png\"}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", createTimestamp)
                        .header("X-Signature", sign(userId, createTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(notNullValue()));

        jdbcTemplate.update("INSERT INTO sys_question_report(question_id, user_id, type, content, status, resolve_remark) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                0L, 1L, "feedback", "{\"question\":\"已解决反馈\",\"remark\":\"历史记录\"}", "resolved", "已处理");

        String listTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/common/question/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", listTimestamp)
                        .header("X-Signature", sign(userId, listTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].quertion").value("已解决反馈"))
                .andExpect(jsonPath("$.data[0].status").value("1"))
                .andExpect(jsonPath("$.data[0].answter").value("已处理"))
                .andExpect(jsonPath("$.data[1].quertion").value("页面按钮文案有误"))
                .andExpect(jsonPath("$.data[1].remark").value("请尽快修复"))
                .andExpect(jsonPath("$.data[1].images", hasSize(2)))
                .andExpect(jsonPath("$.data[1].status").value("0"))
                .andExpect(jsonPath("$.data[1].createTime").value(notNullValue()));
    }

    private String sign(String userId, String timestamp) throws Exception {
        String payload = userId + ":" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                return CompatUtils.toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
