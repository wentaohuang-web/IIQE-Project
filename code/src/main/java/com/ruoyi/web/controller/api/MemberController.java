package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.SysAppUser;
import com.ruoyi.system.domain.RechargeOrder;
import com.ruoyi.system.mapper.ActivityMapper;
import com.ruoyi.system.mapper.AppUserMapper;
import com.ruoyi.system.mapper.RechargeOrderMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class MemberController {

    private final AppUserMapper appUserMapper;
    private final UserRecordMapper userRecordMapper;
    private final ActivityMapper activityMapper;
    private final RechargeOrderMapper rechargeOrderMapper;

    @PostMapping("/member/index")
    public AjaxResult index() {
        Long userId = SecurityUtils.getUserId();
        SysAppUser user = appUserMapper.selectUserById(userId);
        if (user == null) {
            return AjaxResult.error(404, "用户不存在");
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("id", user.getId());
        payload.put("name", user.getNickname());
        payload.put("avatar", normalizeAvatar(user.getAvatar()));
        payload.put("vip", isVip(user) ? "Y" : "N");
        payload.put("expireDay", normalizeExpireDay(user.getMemberExpireAt()));
        payload.put("totalNum", countTotalDone(user.getId()));
        payload.put("days", calculateRemainingDays(user.getMemberExpireAt()));
        payload.put("shareNum", countShareLogs(user));
        payload.put("isPromoter", isPromoter(user));
        payload.put("canInvite", isPromoter(user));
        return AjaxResult.success(payload);
    }

    @PostMapping("/member/info")
    public AjaxResult info() {
        Long userId = SecurityUtils.getUserId();
        SysAppUser user = appUserMapper.selectUserById(userId);
        if (user == null) {
            return AjaxResult.error(404, "用户不存在");
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("id", user.getId());
        payload.put("nickName", user.getNickname());
        payload.put("name", user.getNickname());
        payload.put("avatarUrl", normalizeAvatar(user.getAvatar()));
        payload.put("avatar", normalizeAvatar(user.getAvatar()));
        payload.put("contactPhone", defaultString(user.getContactPhone()));
        payload.put("phone", defaultString(user.getContactPhone()));
        payload.put("email", defaultString(user.getEmail()));
        payload.put("memberType", defaultString(user.getMemberType()));
        return AjaxResult.success(payload);
    }

    @PostMapping("/member/update")
    public AjaxResult update(@RequestBody(required = false) Map<String, Object> body) {
        Long userId = SecurityUtils.getUserId();
        String nickname = trimToNull(body == null ? null : body.get("name"));
        String avatar = trimToNull(body == null ? null : body.get("avatar"));
        String contactPhone = body == null ? null : trimNullable(body.get("phone"));
        String email = body == null ? null : trimNullable(body.get("email"));

        if (nickname == null && avatar == null && contactPhone == null && email == null) {
            return AjaxResult.error(400, "更新内容不能为空");
        }

        appUserMapper.updateProfile(userId, nickname, avatar, contactPhone, email);
        return AjaxResult.success("更新成功");
    }

    @PostMapping("/common/logout")
    public AjaxResult logout() {
        return AjaxResult.success("已退出登录");
    }

    @PostMapping("/member/recharge/sum")
    public AjaxResult rechargeSum() {
        Long userId = SecurityUtils.getUserId();
        return AjaxResult.success(CompatUtils.mapOf("total", rechargeOrderMapper.sumSuccessPayMoneyByUser(userId)));
    }

    @PostMapping("/member/recharge")
    public AjaxResult rechargeList(@RequestBody(required = false) Map<String, Object> body) {
        Long userId = SecurityUtils.getUserId();
        int pageNum = parsePositiveInt(body == null ? null : body.get("pageNum"), 1);
        int pageSize = parsePositiveInt(body == null ? null : body.get("pageSize"), 10);
        int offset = (pageNum - 1) * pageSize;

        List<RechargeOrder> orders = rechargeOrderMapper.selectOrdersByUser(userId, offset, pageSize);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (RechargeOrder order : orders) {
            Map<String, Object> row = new HashMap<>();
            row.put("id", order.getId());
            row.put("goodsName", order.getGoodsName());
            row.put("payMoney", order.getPayMoney());
            row.put("payResult", order.getPayResult());
            row.put("createTime", order.getCreateTime());
            rows.add(row);
        }

        AjaxResult result = AjaxResult.success();
        result.put("rows", rows);
        result.put("total", rechargeOrderMapper.countOrdersByUser(userId));
        return result;
    }

    private String normalizeAvatar(String avatar) {
        return CompatUtils.isBlank(avatar)
                ? "https://yuyukid.com/images/default-avatar.jpg"
                : avatar;
    }

    private String normalizeExpireDay(String expireAt) {
        return expireAt == null ? "" : expireAt;
    }

    private boolean isVip(SysAppUser user) {
        return user != null && user.getMemberType() != null && "vip".equalsIgnoreCase(user.getMemberType());
    }

    private boolean isPromoter(SysAppUser user) {
        return user != null
                && Integer.valueOf(1).equals(user.getIsPromoter())
                && !"revoked".equalsIgnoreCase(defaultString(user.getPromoterStatus()));
    }

    private int countTotalDone(Long userId) {
        return userRecordMapper.countDoneQuestions(userId, 1L);
    }

    private long calculateRemainingDays(String expireAt) {
        if (CompatUtils.isBlank(expireAt)) {
            return 0;
        }
        try {
            long days = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(expireAt));
            return Math.max(days, 0);
        } catch (Exception ex) {
            return 0;
        }
    }

    private long countShareLogs(SysAppUser user) {
        if (!isPromoter(user)) {
            return 0;
        }
        String nickname = defaultString(user.getNickname());
        return activityMapper.selectActivityLogs(null).stream()
                .filter(log -> nickname.equals(log.getActivityName()))
                .count();
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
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

    private int parsePositiveInt(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(String.valueOf(value));
            return parsed > 0 ? parsed : defaultValue;
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }
}