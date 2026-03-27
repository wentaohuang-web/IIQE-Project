package com.ruoyi.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iiqe_recharge_pay_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RechargePayEndpointsIntegrationTest {

    private static final String HMAC_SECRET = "iiqe_v1_default_hmac_secret_change_me";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
        @Order(1)
    void goodsAndCouponValidationShouldMatchRechargePageContract() throws Exception {
        mockMvc.perform(post("/common/goods"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data", hasSize(3)))
                                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].goodsPrice").value(299.00))
                .andExpect(jsonPath("$.data[0].days").value(30));

        mockMvc.perform(post("/pay/check_coupon")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userCouponId\":\"INVITE_AUTO_MATCH\",\"goodsId\":1,\"price\":299}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.discountAmount").value(239.00))
                .andExpect(jsonPath("$.data.finalPrice").value(60.00))
                .andExpect(jsonPath("$.data.msg").value("新人邀新券已生效"));
    }

    @Test
        @Order(2)
    void payFlowShouldCreateOrderSyncSuccessAndExposeRechargeRecords() throws Exception {
        String userId = "1";

        String createTimestamp = String.valueOf(System.currentTimeMillis());
        MvcResult createResult = mockMvc.perform(post("/pay/xcx")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goodsId\":1,\"userCouponId\":\"INVITE_AUTO_MATCH\"}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", createTimestamp)
                        .header("X-Signature", sign(userId, createTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.data").value(notNullValue()))
                .andReturn();

        JsonNode createJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        JsonNode payPayload = objectMapper.readTree(createJson.path("data").path("data").asText());
        String payId = payPayload.path("payId").asText();

        String successTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/pay/success/" + payId)
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", successTimestamp)
                        .header("X-Signature", sign(userId, successTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("支付成功"));

        String sumTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/recharge/sum")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", sumTimestamp)
                        .header("X-Signature", sign(userId, sumTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(359.00));

        String listTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/recharge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pageNum\":1,\"pageSize\":10}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", listTimestamp)
                        .header("X-Signature", sign(userId, listTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.rows", hasSize(2)))
                .andExpect(jsonPath("$.rows[0].id").value(Integer.parseInt(payId)))
                .andExpect(jsonPath("$.rows[0].payResult").value("10"))
                .andExpect(jsonPath("$.rows[0].payMoney").value(60.00));
    }

    @Test
    @Order(3)
    void payFailShouldMarkOrderAsFailed() throws Exception {
        String userId = "1";

        String createTimestamp = String.valueOf(System.currentTimeMillis());
        MvcResult createResult = mockMvc.perform(post("/pay/xcx")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goodsId\":2}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", createTimestamp)
                        .header("X-Signature", sign(userId, createTimestamp)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode createJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        JsonNode payPayload = objectMapper.readTree(createJson.path("data").path("data").asText());
        String payId = payPayload.path("payId").asText();

        String failTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/pay/fail/" + payId)
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", failTimestamp)
                        .header("X-Signature", sign(userId, failTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        String listTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/recharge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pageNum\":1,\"pageSize\":10}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", listTimestamp)
                        .header("X-Signature", sign(userId, listTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].payResult").value("20"));
    }

    @Test
    @Order(4)
    void noPayOrderShouldBeMarkedSuccessImmediately() throws Exception {
        String userId = "1";

        String createTimestamp = String.valueOf(System.currentTimeMillis());
        MvcResult createResult = mockMvc.perform(post("/pay/xcx")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goodsId\":1,\"couponCode\":\"FREE-1\"}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", createTimestamp)
                        .header("X-Signature", sign(userId, createTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.noPay").value(true))
                .andExpect(jsonPath("$.data.payStatus").value("NOPAY"))
                .andReturn();

        JsonNode createJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String payId = createJson.path("data").path("orderId").asText();

        String listTimestamp = String.valueOf(System.currentTimeMillis());
        mockMvc.perform(post("/member/recharge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pageNum\":1,\"pageSize\":10}")
                        .header("X-User-Id", userId)
                        .header("X-Timestamp", listTimestamp)
                        .header("X-Signature", sign(userId, listTimestamp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].id").value(Integer.parseInt(payId)))
                .andExpect(jsonPath("$.rows[0].payResult").value("10"))
                .andExpect(jsonPath("$.rows[0].payMoney").value(0.00));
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
