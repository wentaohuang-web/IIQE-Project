package com.ruoyi.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_auth_endpoints_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AuthEndpointsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void xcxLoginShouldCreateUserAndSupportDualRoutes() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/login/xcx")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"wx-login-code-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").value(notNullValue()))
                .andExpect(jsonPath("$.data.userId").value(notNullValue()))
                .andExpect(jsonPath("$.data.openid").value("xcx_wx-login-code-001"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        long userId = loginJson.path("data").path("userId").asLong();
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE id = ? AND openid = ?",
                Integer.class,
                userId,
                "xcx_wx-login-code-001"
        ));

        mockMvc.perform(post("/common/xcx/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"wx-login-code-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.token").value(notNullValue()));
    }

    @Test
    void xcxPhoneAndSmsShouldReturnDeterministicPayload() throws Exception {
        mockMvc.perform(post("/common/xcx/phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"phone-bind-13812345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.phone").value("13812345678"));

        mockMvc.perform(post("/common/sms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mobile\":\"13812345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.mobile").value("13812345678"))
                .andExpect(jsonPath("$.data.sent").value(true))
                .andExpect(jsonPath("$.data.code").value("123456"));
    }

    @Test
    void registerShouldCreateAndUpdateUserProfile() throws Exception {
        MvcResult createResult = mockMvc.perform(post("/member/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"register-user\",\"avatar\":\"https://img.example.com/u2.png\",\"mobile\":\"13700000001\",\"email\":\"register@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userId").value(notNullValue()))
                .andExpect(jsonPath("$.data.mobile").value("13700000001"))
                .andExpect(jsonPath("$.data.token").value(notNullValue()))
                .andReturn();

        JsonNode createJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long userId = createJson.path("data").path("userId").asLong();
        assertNotNull(userId);
        assertEquals("register-user", jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE id = ?",
                String.class,
                userId
        ));
        assertEquals("13700000001", jdbcTemplate.queryForObject(
                "SELECT phone FROM sys_user WHERE id = ?",
                String.class,
                userId
        ));

        mockMvc.perform(post("/member/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"register-user-updated\",\"avatar\":\"https://img.example.com/u2-new.png\",\"mobile\":\"13700000001\",\"email\":\"register2@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.nickname").value("register-user-updated"));

        assertEquals("register-user-updated", jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE id = ?",
                String.class,
                userId
        ));
        assertEquals("register2@example.com", jdbcTemplate.queryForObject(
                "SELECT email FROM sys_user WHERE id = ?",
                String.class,
                userId
        ));
    }
}
