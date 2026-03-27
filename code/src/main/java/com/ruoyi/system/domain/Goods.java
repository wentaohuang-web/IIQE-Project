package com.ruoyi.system.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Goods {
    private Long id;
    private String goodsName;
    private BigDecimal goodsPrice;
    private BigDecimal underlinePrice;
    private String remark;
    private String tag;
    private Integer days;
    private Integer status;
    private LocalDateTime createTime;
}