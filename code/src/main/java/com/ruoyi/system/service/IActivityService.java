package com.ruoyi.system.service;

import com.ruoyi.system.domain.Activity;
import com.ruoyi.system.domain.ActivityLog;

import java.util.List;
import java.util.Map;

/**
 * 活动管理 Service
 */
public interface IActivityService {

    List<Activity> listActivities(String type, String status);

    void saveActivity(Activity activity);

    void updateActivity(Activity activity);

    Map<String, Object> activityStats();

    List<ActivityLog> activityLogs(Long activityId);

    String exportActivityLogsCsv(Long activityId);

    String distributeCoupon(Long activityId, Integer count);
}
