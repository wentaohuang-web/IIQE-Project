package com.ruoyi.web.controller.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.Goods;
import com.ruoyi.system.domain.RechargeOrder;
import com.ruoyi.system.mapper.GoodsMapper;
import com.ruoyi.system.mapper.RechargeOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class PayController {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final GoodsMapper goodsMapper;
    private final RechargeOrderMapper rechargeOrderMapper;

    @PostMapping("/pay/check_coupon")
    public AjaxResult checkCoupon(@RequestBody(required = false) Map<String, Object> body) {
        Long goodsId = parseLong(body == null ? null : body.get("goodsId"));
        BigDecimal price = parseAmount(body == null ? null : body.get("price"));
        String code = trimToNull(body == null ? null : body.get("code"));
        String userCouponId = trimToNull(body == null ? null : body.get("userCouponId"));

        if (goodsId == null || price == null) {
            return AjaxResult.error(400, "goodsId 和 price 不能为空");
        }

        Goods goods = goodsMapper.selectGoodsById(goodsId);
        if (goods == null) {
            return AjaxResult.error(404, "商品不存在");
        }

        Map<String, Object> payload = buildCouponResult(price, code, userCouponId);
        return AjaxResult.success(payload);
    }

    @PostMapping("/pay/xcx")
    public AjaxResult createOrder(@RequestBody(required = false) Map<String, Object> body) {
        Long userId = SecurityUtils.getUserId();
        Long goodsId = parseLong(body == null ? null : body.get("goodsId"));
        String couponCode = trimToNull(body == null ? null : body.get("couponCode"));
        if (couponCode == null) {
            couponCode = trimToNull(body == null ? null : body.get("code"));
        }
        String userCouponId = trimToNull(body == null ? null : body.get("userCouponId"));

        if (goodsId == null) {
            return AjaxResult.error(400, "goodsId 不能为空");
        }

        Goods goods = goodsMapper.selectGoodsById(goodsId);
        if (goods == null) {
            return AjaxResult.error(404, "商品不存在");
        }

        BigDecimal originPrice = goods.getGoodsPrice();
        Map<String, Object> couponResult = buildCouponResult(originPrice, couponCode, userCouponId);
        BigDecimal discountAmount = new BigDecimal(String.valueOf(couponResult.get("discountAmount")));
        BigDecimal finalPrice = new BigDecimal(String.valueOf(couponResult.get("finalPrice")));

        RechargeOrder order = new RechargeOrder();
        order.setUserId(userId);
        order.setGoodsId(goods.getId());
        order.setGoodsName(goods.getGoodsName());
        order.setPayMoney(finalPrice);
        order.setDiscountAmount(discountAmount);
        order.setCouponCode(couponCode);
        order.setUserCouponId(userCouponId);
        boolean noPay = finalPrice.compareTo(BigDecimal.ZERO) <= 0;
        order.setPayResult(noPay ? "10" : "00");
        order.setUpdateTime(LocalDateTime.now());
        rechargeOrderMapper.insertOrder(order);

        String payId = String.valueOf(order.getId());
        if (noPay) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("orderId", payId);
            result.put("payId", payId);
            result.put("noPay", true);
            result.put("payStatus", "NOPAY");
            result.put("data", "NOPAY");
            return AjaxResult.success(result);
        }

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("timestamp", String.valueOf(System.currentTimeMillis()));
        params.put("nonceStr", "nonce-" + order.getId());
        params.put("prepayId", "prepay-" + order.getId());
        params.put("signType", "MD5");
        params.put("paySign", "mock-sign-" + order.getId());

        Map<String, Object> payloadMap = new LinkedHashMap<>();
        payloadMap.put("payId", payId);
        payloadMap.put("params", params);
        String payload = toJson(payloadMap);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", payId);
        result.put("payId", payId);
        result.put("noPay", false);
        result.put("payStatus", "PAYING");
        result.put("payParams", params);
        result.put("params", params);
        result.put("data", payload);
        return AjaxResult.success(result);
    }

    @PostMapping("/pay/success/{orderId}")
    public AjaxResult paySuccess(@PathVariable Long orderId) {
        RechargeOrder order = rechargeOrderMapper.selectOrderById(orderId);
        if (order == null) {
            return AjaxResult.error(404, "订单不存在");
        }
        rechargeOrderMapper.updateOrderStatus(orderId, "10");
        return AjaxResult.success("支付成功");
    }

    @PostMapping("/pay/fail/{orderId}")
    public AjaxResult payFail(@PathVariable Long orderId) {
        RechargeOrder order = rechargeOrderMapper.selectOrderById(orderId);
        if (order == null) {
            return AjaxResult.error(404, "订单不存在");
        }
        rechargeOrderMapper.updateOrderStatus(orderId, "20");
        return AjaxResult.success("支付失败已记录");
    }

    private Map<String, Object> buildCouponResult(BigDecimal originPrice, String code, String userCouponId) {
        BigDecimal discountAmount = BigDecimal.ZERO;
        boolean valid = false;
        String message = "优惠码无效";

        String effectiveCode = userCouponId != null ? userCouponId : code;
        if (effectiveCode != null) {
            if ("INVITE_AUTO_MATCH".equalsIgnoreCase(effectiveCode)) {
                valid = true;
                BigDecimal targetPrice = new BigDecimal("60.00");
                discountAmount = originPrice.subtract(targetPrice).max(BigDecimal.ZERO);
                message = "新人邀新券已生效";
            } else if (effectiveCode.startsWith("SHARE-")) {
                valid = true;
                discountAmount = originPrice;
                message = "分享券已生效";
            } else if (effectiveCode.toUpperCase().startsWith("HALF")) {
                valid = true;
                discountAmount = originPrice.divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);
                message = "半价券已生效";
            } else if (effectiveCode.toUpperCase().startsWith("FREE")) {
                valid = true;
                discountAmount = originPrice;
                message = "免费券已生效";
            }
        }

        BigDecimal finalPrice = originPrice.subtract(discountAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        discountAmount = discountAmount.setScale(2, RoundingMode.HALF_UP);

        Map<String, Object> payload = new HashMap<>();
        payload.put("valid", valid);
        payload.put("discountAmount", discountAmount);
        payload.put("finalPrice", finalPrice);
        payload.put("msg", message);
        return payload;
    }

    private String trimToNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal parseAmount(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String toJson(Object value) {
        try {
            return OBJECT_MAPPER.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("支付参数序列化失败", ex);
        }
    }
}
