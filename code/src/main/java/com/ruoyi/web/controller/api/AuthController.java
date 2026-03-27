package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.system.domain.SysAppUser;
import com.ruoyi.system.mapper.AppUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private final AppUserMapper appUserMapper;

    @PostMapping({"/login/xcx", "/common/xcx/login"})
    public AjaxResult xcxLogin(@RequestBody(required = false) Map<String, Object> body) {
        String code = trimToNull(body == null ? null : body.get("code"));
        if (code == null) {
            return AjaxResult.error(400, "code 不能为空");
        }

        String openid = "xcx_" + sanitizeCode(code);
        SysAppUser user = appUserMapper.selectUserByOpenid(openid);
        if (user == null) {
            user = new SysAppUser();
            user.setNickname("微信用户");
            user.setOpenid(openid);
            user.setAvatar("");
            user.setPhone("");
            user.setContactPhone("");
            user.setEmail("");
            user.setMemberType("trial");
            user.setMemberExpireAt("");
            user.setIsPromoter(0);
            user.setPromoterStatus("normal");
            user.setTrialCount(0);
            user.setDailyLimit(200);
            user.setAvgSpeedMs(15000D);
            appUserMapper.insertUser(user);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("token", buildToken(user));
        payload.put("userId", user.getId());
        payload.put("openid", user.getOpenid());
        payload.put("nickname", user.getNickname());
        return AjaxResult.success(payload);
    }

    @PostMapping("/common/xcx/phone")
    public AjaxResult xcxPhone(@RequestBody(required = false) Map<String, Object> body) {
        String code = trimToNull(body == null ? null : body.get("code"));
        if (code == null) {
            return AjaxResult.error(400, "code 不能为空");
        }
        return AjaxResult.success(CompatUtils.mapOf("phone", derivePhone(code)));
    }

    @PostMapping("/common/sms")
    public AjaxResult sendSms(@RequestBody(required = false) Map<String, Object> body) {
        String mobile = trimToNull(body == null ? null : body.get("mobile"));
        if (mobile == null) {
            return AjaxResult.error(400, "mobile 不能为空");
        }
        return AjaxResult.success(CompatUtils.mapOf("mobile", mobile, "sent", true, "code", "123456"));
    }

    @PostMapping("/member/register")
    public AjaxResult register(@RequestBody(required = false) Map<String, Object> body) {
        String mobile = trimToNull(body == null ? null : body.get("mobile"));
        String nickname = trimToNull(body == null ? null : body.get("name"));
        if (mobile == null) {
            return AjaxResult.error(400, "mobile 不能为空");
        }
        if (nickname == null) {
            return AjaxResult.error(400, "name 不能为空");
        }

        SysAppUser user = appUserMapper.selectUserByPhone(mobile);
        String openid = "mobile_" + mobile;
        if (user == null) {
            user = new SysAppUser();
            user.setNickname(nickname);
            user.setOpenid(openid);
            user.setAvatar(defaultString(trimToNull(body.get("avatar"))));
            user.setPhone(mobile);
            user.setContactPhone(mobile);
            user.setEmail(defaultString(trimNullable(body.get("email"))));
            user.setMemberType("trial");
            user.setMemberExpireAt("");
            user.setIsPromoter(0);
            user.setPromoterStatus("normal");
            user.setTrialCount(0);
            user.setDailyLimit(200);
            user.setAvgSpeedMs(15000D);
            appUserMapper.insertUser(user);
        } else {
            appUserMapper.updateRegisterProfile(user.getId(), nickname,
                    trimToNull(body.get("avatar")),
                    mobile, mobile,
                    trimNullable(body.get("email")),
                    CompatUtils.isBlank(user.getOpenid()) ? openid : user.getOpenid());
            user = appUserMapper.selectUserById(user.getId());
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("token", buildToken(user));
        payload.put("userId", user.getId());
        payload.put("mobile", mobile);
        payload.put("nickname", user.getNickname());
        return AjaxResult.success(payload);
    }

    private String trimToNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private String trimNullable(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }

    private String sanitizeCode(String code) {
        return code.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private String derivePhone(String code) {
        String digits = code.replaceAll("\\D", "");
        if (digits.length() >= 11) {
            return digits.substring(digits.length() - 11);
        }
        int hash = Math.abs(code.hashCode());
        String suffix = String.format("%08d", hash % 100000000);
        return "13" + suffix.substring(0, 9);
    }

    private String buildToken(SysAppUser user) {
        String raw = user.getId() + ":" + defaultString(user.getOpenid());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}