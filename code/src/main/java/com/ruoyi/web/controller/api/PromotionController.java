package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.Activity;
import com.ruoyi.system.domain.ActivityLog;
import com.ruoyi.system.domain.SysAppUser;
import com.ruoyi.system.mapper.ActivityMapper;
import com.ruoyi.system.mapper.AppUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.stream.Collectors;
import java.util.*;

/**
 * P1-10: C端推广/优惠券接口
 * 前端 promotion.js 调用 /member/coupon/share_info (原始路径)
 * 此 Controller 注册为 /api/promotion 统一收口, 同时兼容 /member/coupon 前缀
 *
 * 注: promotion.js 使用 post('/member/coupon/share_info') 获取分享券数据
 * 后续应统一迁移为 /api/promotion/share-info
 */
@RestController
@RequiredArgsConstructor
public class PromotionController {

    private final ActivityMapper activityMapper;
    private final AppUserMapper appUserMapper;

    private List<Activity> loadPromotionActivities() {
        List<Activity> activities = new ArrayList<>(activityMapper.selectActivityList("promotion", "active"));
        if (activities.isEmpty()) {
            activities.addAll(activityMapper.selectActivityList("invite", "running"));
        }
        return activities;
    }

    private List<Map<String, Object>> buildUsedRecords(List<Activity> activities) {
        if (activities.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> activityIds = activities.stream()
                .map(Activity::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        return activityMapper.selectActivityLogs(null).stream()
                .filter(log -> activityIds.contains(log.getActivityId()))
                .filter(log -> "invite_success".equals(log.getAction()) || "coupon_use".equals(log.getAction()))
                .map(log -> {
                    Map<String, Object> record = new HashMap<>();
                    record.put("id", log.getId());
                    record.put("userId", null);
                    record.put("userName", log.getNickname());
                    record.put("phone", "");
                    record.put("avatar", "");
                    record.put("useTime", log.getCreateTime());
                    record.put("couponName", Optional.ofNullable(log.getDetail()).filter(detail -> !CompatUtils.isBlank(detail)).orElse(log.getActivityName()));
                    record.put("couponCode", "ACT-" + log.getActivityId() + "-" + log.getId());
                    return record;
                })
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildMyCoupons(Long userId, SysAppUser user, List<Activity> activities) {
        if (userId == null || user == null || activities.isEmpty()) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> coupons = new ArrayList<>();
        for (Activity activity : activities) {
            if (activity.getId() == null) {
                continue;
            }
            Map<String, Object> coupon = new HashMap<>();
            coupon.put("id", activity.getId());
            coupon.put("name", activity.getName() + "分享券");
            coupon.put("type", resolveCouponType(user));
            coupon.put("value", resolveCouponValue(user));
            coupon.put("desc", "分享好友下单可用");
            coupon.put("expiry", formatExpiry(activity.getEndTime()));
            coupon.put("code", buildCouponCode(userId, activity.getId()));
            coupons.add(coupon);
        }
        return coupons;
    }

    private String resolveCouponType(SysAppUser user) {
        return "VIP".equalsIgnoreCase(Optional.ofNullable(user.getMemberType()).orElse("")) ? "FREE" : "HALF";
    }

    private String resolveCouponValue(SysAppUser user) {
        return "VIP".equalsIgnoreCase(Optional.ofNullable(user.getMemberType()).orElse("")) ? "免费" : "5折";
    }

    private String buildCouponCode(Long userId, Long activityId) {
        return "SHARE-" + userId + "-" + activityId;
    }

    private String formatExpiry(Object endTime) {
        if (endTime == null) {
            return "";
        }
        String text = String.valueOf(endTime);
        int separator = text.indexOf('T');
        return separator > 0 ? text.substring(0, separator) : text;
    }

    private Map<String, Object> buildShareInfoPayload(Long userId) {
        List<Activity> activities = loadPromotionActivities();
        SysAppUser user = userId == null ? null : appUserMapper.selectUserById(userId);

        List<Map<String, Object>> coupons = buildMyCoupons(userId, user, activities);
        List<Map<String, Object>> usedRecords = buildUsedRecords(activities);
        Map<String, Object> stats = CompatUtils.mapOf(
                "totalCoupons", coupons.size(),
                "usedCount", usedRecords.size()
        );

        Map<String, Object> result = new HashMap<>();
        result.put("activities", activities);
        result.put("totalCoupons", stats.get("totalCoupons"));
        result.put("usedCount", stats.get("usedCount"));
        result.put("coupons", coupons);
        result.put("usedRecords", usedRecords);
        result.put("stats", stats);
        result.put("myCoupons", coupons);
        return result;
    }

    /**
     * 分享券信息 (新路由)
     * GET /api/promotion/share-info
     */
    @GetMapping("/api/promotion/share-info")
    public AjaxResult shareInfo() {
        Long userId = SecurityUtils.getUserId();
        return AjaxResult.success(buildShareInfoPayload(userId));
    }

    /**
     * 兼容旧路由: POST /member/coupon/share_info
     * 前端 promotion.js 当前使用此路由
     */
    @PostMapping("/member/coupon/share_info")
    public AjaxResult shareInfoLegacy() {
        return shareInfo();
    }
}
