package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * C端用户实体 (对应 sys_user 表)
 */
@Data
public class SysAppUser {
    private Long id;
    private String nickname;
    private String openid;
    private String avatar;
    private String phone;
    private String contactPhone;
    private String email;
    /** 会员类型: trial, vip */
    private String memberType;
    private String memberExpireAt;
    /** 是否为推广员/助教 */
    private Integer isPromoter;
    /** 推广员状态: normal, revoked */
    private String promoterStatus;
    private Integer trialCount;
    /** 单日刷题上限(非VIP) */
    private Integer dailyLimit;
    /** EMA指数平滑动态平均手速(毫秒) */
    private Double avgSpeedMs;
    private LocalDateTime createdAt;
}
