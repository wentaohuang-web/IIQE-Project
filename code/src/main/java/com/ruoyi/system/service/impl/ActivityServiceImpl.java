package com.ruoyi.system.service.impl;

import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.system.domain.Activity;
import com.ruoyi.system.domain.ActivityLog;
import com.ruoyi.system.mapper.ActivityMapper;
import com.ruoyi.system.service.IActivityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ActivityServiceImpl implements IActivityService {

    private final ActivityMapper activityMapper;

    @Override
    public List<Activity> listActivities(String type, String status) {
        return activityMapper.selectActivityList(type, status);
    }

    @Override
    public void saveActivity(Activity activity) {
        activityMapper.insertActivity(activity);
    }

    @Override
    public void updateActivity(Activity activity) {
        activityMapper.updateActivity(activity);
    }

    @Override
    public Map<String, Object> activityStats() {
        List<Activity> activities = activityMapper.selectActivityList(null, null);
        List<ActivityLog> logs = activityMapper.selectActivityLogs(null);

        // 从 Activity.participants 聚合总参与人数
        int totalParticipants = activities.stream()
                .mapToInt(a -> a.getParticipants() != null ? a.getParticipants() : 0)
                .sum();
        long coupons = logs.stream().filter(l -> "coupon_send".equals(l.getAction())).count();
        long invites = logs.stream().filter(l -> "invite_success".equals(l.getAction())).count();
        double rate = totalParticipants > 0 ? (invites * 100.0 / totalParticipants) : 0D;

        return CompatUtils.mapOf(
                "totalParticipants", totalParticipants,
                "newUsers", invites,
                "couponCount", coupons,
                "conversionRate", String.format("%.2f%%", rate)
        );
    }

    @Override
    public List<ActivityLog> activityLogs(Long activityId) {
        return activityMapper.selectActivityLogs(activityId);
    }

    @Override
    public String exportActivityLogsCsv(Long activityId) {
        List<ActivityLog> list = activityLogs(activityId);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("id,activityId,createTime,action,detail\n");
        for (ActivityLog log : list) {
            sb.append(log.getId()).append(",")
                    .append(log.getActivityId()).append(",")
                    .append(log.getCreateTime()).append(",")
                    .append(log.getAction()).append(",")
                    .append(log.getDetail()).append("\n");
        }
        return sb.toString();
    }

    @Override
    public String distributeCoupon(Long activityId, Integer count) {
        activityMapper.increaseParticipants(activityId, count);
        ActivityLog log = new ActivityLog();
        log.setActivityId(activityId);
        log.setAction("coupon_send");
        log.setActivityName("系统");
        log.setNickname("批量用户");
        log.setDetail(count + "张");
        log.setCreateTime(LocalDateTime.now());
        activityMapper.insertActivityLog(log);
        return "发券成功，共发放 " + count + " 张";
    }
}
