package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.Activity;
import com.ruoyi.system.domain.ActivityLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 活动 Mapper
 */
@Mapper
public interface ActivityMapper {

    List<Activity> selectActivityList(@Param("type") String type, @Param("status") String status);

    Activity selectActivityById(@Param("id") Long id);

    int insertActivity(Activity activity);

    int updateActivity(Activity activity);

    int increaseParticipants(@Param("id") Long id, @Param("delta") int delta);

    // ---- 活动日志 ----

    List<ActivityLog> selectActivityLogs(@Param("activityId") Long activityId);

    int insertActivityLog(ActivityLog log);
}
