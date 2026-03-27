package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 大类课程实体 (对应 sys_course 表)
 */
@Data
public class Course {
    private Long id;
    private String name;
    private String code;
    private Integer status;
    private String remark;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
}
