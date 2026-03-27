package com.ruoyi.system.service;

import com.ruoyi.system.domain.SysAppUser;
import com.ruoyi.system.domain.UserLearning;

import java.util.List;
import java.util.Map;

/**
 * C端用户管理 Service (B端管理视角)
 */
public interface IAppUserService {

    // ---- 注册用户管理 ----
    List<SysAppUser> listRegisterUsers(String keyword, String memberType);

    String exportRegisterUsersCsv(String keyword, String memberType);

    void renewUser(Long id, String expireAt);

    void deleteUser(Long id);

    // ---- 学习用户管理 ----
    List<UserLearning> listLearningUsers(Long subjectId, String status);

    String exportLearningUsersCsv(Long subjectId, String status);

    Map<String, Object> learningReport(Long userId);

    void resetLearning(Long userId);
}
