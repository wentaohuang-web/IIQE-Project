package com.ruoyi.integration;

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

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_member_endpoints_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class MemberEndpointsIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void memberRoutesShouldExposeProfileAndSupportUpdate() throws Exception {
        String userId = "1";

        String indexTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/index")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", indexTimestamp)
                        .header("X-Signature", sign(userId, indexTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.name").value(notNullValue()))
                .andExpect(jsonPath("$.data.vip").value("Y"))
                .andExpect(jsonPath("$.data.totalNum").value(2))
                .andExpect(jsonPath("$.data.shareNum").value(0))
                .andExpect(jsonPath("$.data.canInvite").value(false));

        String infoTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/info")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", infoTimestamp)
                        .header("X-Signature", sign(userId, infoTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.nickName").value(notNullValue()))
                .andExpect(jsonPath("$.data.avatarUrl").value(notNullValue()))
                .andExpect(jsonPath("$.data.contactPhone").value(""))
                .andExpect(jsonPath("$.data.email").value(""));

        String updateTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"member-user-1\",\"avatar\":\"https://img.example.com/u1.png\",\"phone\":\"13900000000\",\"email\":\"test@example.com\"}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", updateTimestamp)
                        .header("X-Signature", sign(userId, updateTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("更新成功"));

        String reloadTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/info")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", reloadTimestamp)
                        .header("X-Signature", sign(userId, reloadTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.nickName").value("member-user-1"))
                .andExpect(jsonPath("$.data.avatarUrl").value("https://img.example.com/u1.png"))
                .andExpect(jsonPath("$.data.contactPhone").value("13900000000"))
                .andExpect(jsonPath("$.data.email").value("test@example.com"));
    }

    @Test
    void memberUpdateShouldRejectEmptyPayloadAndLogoutShouldSucceed() throws Exception {
        String userId = "1";

        String emptyUpdateTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", emptyUpdateTimestamp)
                        .header("X-Signature", sign(userId, emptyUpdateTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("更新内容不能为空"));

        String logoutTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/common/logout")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", logoutTimestamp)
                        .header("X-Signature", sign(userId, logoutTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("已退出登录"));
    }

    private String sign(String userId, String timestamp) throws Exception {
        String payload = userId + ":" + timestamp;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                return CompatUtils.toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
