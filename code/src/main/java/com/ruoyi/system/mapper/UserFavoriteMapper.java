package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.UserFavorite;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户收藏 Mapper
 */
@Mapper
public interface UserFavoriteMapper {

    /** 查询收藏记录 */
    UserFavorite selectByUserAndQuestion(@Param("userId") Long userId, @Param("questionId") Long questionId);

    /** 插入收藏 */
    int insertFavorite(@Param("userId") Long userId, @Param("questionId") Long questionId);

    /** 删除收藏 */
    int deleteFavorite(@Param("userId") Long userId, @Param("questionId") Long questionId);

    /** 用户收藏列表 (带题目内容) */
    List<UserFavorite> selectFavoriteList(@Param("userId") Long userId, @Param("subjectId") Long subjectId);
}
