package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 活动日志实体 (对应 activity_logs 表)
 * 记录活动参与、优惠券发放等操作
 */
@Data
public class ActivityLog {
    private Long id;
    private Long activityId;
    private Long userId;
    /** join / coupon_grant / coupon_use */
    private String action;
    /** JSON 格式，存储操作详情 */
    private String detail;
    private LocalDateTime createTime;

    // ---------- 关联查询冗余字段 ----------
    private String activityName;
    private String nickname;
}
