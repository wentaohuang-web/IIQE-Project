package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 活动实体 (对应 activities 表)
 */
@Data
public class Activity {
    private Long id;
    /** trial / coupon / promotion */
    private String type;
    private String name;
    private String description;
    /** active / inactive */
    private String status;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    /** JSON 格式，存储活动特定配置 */
    private String config;
    /** 参与人数 */
    private Integer participants;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
}
