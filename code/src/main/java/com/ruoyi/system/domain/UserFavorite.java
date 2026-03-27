package com.ruoyi.system.domain;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户收藏实体 (对应 user_favorites 表)
 */
@Data
public class UserFavorite {
    private Long id;
    private Long userId;
    private Long questionId;
    private LocalDateTime createTime;

    // ---------- 关联查询冗余字段 ----------
    private String nickname;
    private String questionContent;
}
