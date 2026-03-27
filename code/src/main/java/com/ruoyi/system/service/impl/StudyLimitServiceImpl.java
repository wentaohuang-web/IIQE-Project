package com.ruoyi.system.service.impl;

import com.ruoyi.system.domain.SysAppUser;
import com.ruoyi.system.mapper.AppUserMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.IStudyLimitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;

/**
 * 每日刷题限额服务实现
 * design.md + 参考代码: DAILY_FREE_QUESTION_LIMIT
 *
 * V1.5 实现: 已迁移至 Redis INCR + TTL
 * - Key: daily_limit:{userId}:{date}
 * - TTL: 26 小时 (跨日自然过期, 无需手动清理)
 * - 原子递增, 支持多实例部署
 *
 * 逻辑:
 * 1. VIP 用户: 不限额 (直接返回 true)
 * 2. 非VIP 用户: 每日上限取 sys_user.daily_limit (默认 200), 可配置
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class StudyLimitServiceImpl implements IStudyLimitService {

    private static final int DEFAULT_DAILY_LIMIT = 200;
    private static final String DAILY_LIMIT_KEY_PREFIX = "daily_limit:";
    /** TTL 26 小时: 足够覆盖一天 + 一些缓冲 */
    private static final Duration DAILY_LIMIT_TTL = Duration.ofHours(26);

    private final AppUserMapper appUserMapper;
    private final UserRecordMapper userRecordMapper;
    private final StringRedisTemplate stringRedisTemplate;

    private String dailyKey(Long userId) {
        return DAILY_LIMIT_KEY_PREFIX + userId + ":" + LocalDate.now();
    }

    @Override
    public boolean checkDailyLimit(Long userId) {
        if (isVip(userId)) {
            return true;
        }
        int limit = getDailyLimit(userId);
        int used = getTodayUsedCount(userId);
        return used < limit;
    }

    @Override
    public boolean incrementAndCheckDailyLimit(Long userId) {
        if (isVip(userId)) {
            return true;
        }
        int limit = getDailyLimit(userId);
        String key = dailyKey(userId);
        // Redis INCR 原子递增
        Long newVal = stringRedisTemplate.opsForValue().increment(key);
        if (newVal != null && newVal == 1) {
            // 首次写入时设置 TTL
            stringRedisTemplate.expire(key, DAILY_LIMIT_TTL);
        }
        if (newVal != null && newVal > limit) {
            // 超限, 回退
            stringRedisTemplate.opsForValue().decrement(key);
            return false;
        }
        return true;
    }

    @Override
    public int getTodayUsedCount(Long userId) {
        String key = dailyKey(userId);
        String val = stringRedisTemplate.opsForValue().get(key);
        return val != null ? Integer.parseInt(val) : 0;
    }

    @Override
    public int getRemainingQuota(Long userId) {
        if (isVip(userId)) {
            return Integer.MAX_VALUE;
        }
        int limit = getDailyLimit(userId);
        int used = getTodayUsedCount(userId);
        return Math.max(0, limit - used);
    }

    private boolean isVip(Long userId) {
        try {
            SysAppUser user = appUserMapper.selectUserById(userId);
            return user != null && "vip".equalsIgnoreCase(user.getMemberType());
        } catch (Exception e) {
            log.warn("查询用户VIP状态失败, userId={}, 默认非VIP", userId, e);
            return false;
        }
    }

    private int getDailyLimit(Long userId) {
        try {
            SysAppUser user = appUserMapper.selectUserById(userId);
            if (user != null && user.getDailyLimit() != null && user.getDailyLimit() > 0) {
                return user.getDailyLimit();
            }
        } catch (Exception e) {
            log.warn("查询用户限额失败, userId={}, 使用默认值", userId, e);
        }
        return DEFAULT_DAILY_LIMIT;
    }
}
