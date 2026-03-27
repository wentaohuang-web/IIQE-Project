package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.SysAppUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * C端用户 Mapper (B端管理视角)
 */
@Mapper
public interface AppUserMapper {

    List<SysAppUser> selectRegisterUserList(@Param("keyword") String keyword,
                                            @Param("memberType") String memberType);

    SysAppUser selectUserById(@Param("id") Long id);

    SysAppUser selectUserByOpenid(@Param("openid") String openid);

    SysAppUser selectUserByPhone(@Param("phone") String phone);

    Double selectAvgSpeedMs(@Param("id") Long id);

    int updateAvgSpeedMs(@Param("id") Long id, @Param("avgSpeedMs") Double avgSpeedMs);

    int renewUser(@Param("id") Long id, @Param("expireAt") String expireAt);

    int updateProfile(@Param("id") Long id,
                      @Param("nickname") String nickname,
                      @Param("avatar") String avatar,
                      @Param("contactPhone") String contactPhone,
                      @Param("email") String email);

    int insertUser(SysAppUser user);

    int updateRegisterProfile(@Param("id") Long id,
                              @Param("nickname") String nickname,
                              @Param("avatar") String avatar,
                              @Param("phone") String phone,
                              @Param("contactPhone") String contactPhone,
                              @Param("email") String email,
                              @Param("openid") String openid);

    int deleteUserById(@Param("id") Long id);
}
