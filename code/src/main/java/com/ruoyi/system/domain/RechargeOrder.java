package com.ruoyi.system.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RechargeOrder {
    private Long id;
    private Long userId;
    private Long goodsId;
    private String goodsName;
    private BigDecimal payMoney;
    private BigDecimal discountAmount;
    private String couponCode;
    private String userCouponId;
    private String payResult;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}