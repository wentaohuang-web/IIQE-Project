package com.ruoyi.system.service.impl;

import com.ruoyi.framework.config.StudyAlgorithmProperties;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.IScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 精选千题 Scope 服务实现
 * design.md §2.2: 四梯队级联筛选 + 弹性名额流转 (Elastic IDs Waterfall)
 *
 * V1.5 实现: 已迁移至 Redis Set — key = scope:{userId}:{subjectId}
 * - TTL = daysLeft + 3 天, 若缺少考试日期则回退到 fallback-ttl-hours
 * - 无 500 条目容量上限 (Redis 不受 JVM 堆限制)
 * - 服务器重启不丢失 Scope
 *
 * 梯队优先级:
 * 1. 必做押题 (is_must_do) — 无视容量
 * 2. 二战复仇者 (Re-take Avengers) — 基准 100 题
 * 3. 避坑指南 (High Error Rate) — 基准 400 题 + 上级顺延
 * 4. 最新考点 (Fresh Blood) — 基准 300 题 + 上级顺延
 * 5. 智能补齐 (Smart Fill / Cold Start) — 补满至 1000 题
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ScopeServiceImpl implements IScopeService {

    private final QuestionMapper questionMapper;
    private final UserRecordMapper userRecordMapper;
    private final ChapterMapper chapterMapper;
    private final UserLearningMapper userLearningMapper;
    private final StudyAlgorithmProperties properties;
    private final StringRedisTemplate stringRedisTemplate;

    /** Redis key 前缀 */
    private static final String SCOPE_KEY_PREFIX = "scope:";

    private String scopeKey(Long userId, Long subjectId) {
        return SCOPE_KEY_PREFIX + userId + ":" + subjectId;
    }

    @Override
    public Set<Long> getOrGenerateScope(Long userId, Long subjectId, boolean isRetake) {
        String key = scopeKey(userId, subjectId);

        // 从 Redis Set 读取
        Set<String> members = stringRedisTemplate.opsForSet().members(key);
        if (members != null && !members.isEmpty()) {
            return members.stream().map(Long::valueOf).collect(Collectors.toSet());
        }

        // 不存在或已过期, 重新生成
        generateScope(userId, subjectId, isRetake);

        members = stringRedisTemplate.opsForSet().members(key);
        if (members != null && !members.isEmpty()) {
            return members.stream().map(Long::valueOf).collect(Collectors.toSet());
        }
        return Collections.emptySet();
    }

    @Override
    @Transactional(readOnly = true)
    public void generateScope(Long userId, Long subjectId, boolean isRetake) {
        String key = scopeKey(userId, subjectId);
        Set<Long> scope = new LinkedHashSet<>();

        StudyAlgorithmProperties.Scope scopeConfig = properties.getScope();
        int targetTotal = scopeConfig.getTargetTotal();  // 1000

        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        double totalWeight = chapters.stream()
                .mapToDouble(c -> c.getWeight() != null ? c.getWeight() : 0)
                .sum();
        if (totalWeight <= 0) {
            totalWeight = chapters.size() * (100.0 / chapters.size());
        }

        // ===== 梯队 0: 必做押题 (无视 Scope 容量) =====
        List<Long> mustDoIds = questionMapper.findMustDoIds(subjectId, Collections.emptyList());
        scope.addAll(mustDoIds);
        log.info("Scope 生成 [必做押题]: userId={}, subjectId={}, count={}", userId, subjectId, mustDoIds.size());

        // ===== 梯队 1: 二战复仇者 (Re-take Avengers) =====
        int retakeQuota = scopeConfig.getRetakeQuota(); // 100
        int actualRetake = 0;
        if (isRetake) {
            // 抽取历史 lapses >= 5 的极难错题, 按 lapses DESC, update_time DESC
            List<Long> hardIds = userRecordMapper.selectHardQuestionIds(userId, subjectId, 5, retakeQuota);
            scope.addAll(hardIds);
            actualRetake = hardIds.size();
            log.info("Scope 生成 [二战复仇者]: count={}", actualRetake);
        }
        // 弹性名额: 复仇者未用完的名额顺延到避坑指南
        int retakeOverflow = retakeQuota - actualRetake;

        // ===== 梯队 2: 避坑指南 (High Error Rate) =====
        int errorPoolQuota = scopeConfig.getErrorPoolQuota() + retakeOverflow; // 400 + overflow
        int actualErrorPool = 0;
        for (Chapter ch : chapters) {
            double w = ch.getWeight() != null ? ch.getWeight() : (100.0 / chapters.size());
            int chapterQuota = (int) Math.round(errorPoolQuota * (w / totalWeight));
            if (chapterQuota <= 0) continue;

            List<Long> excludeList = new ArrayList<>(scope);
            List<Long> ids = questionMapper.findHighErrorByChapter(subjectId, ch.getId(), excludeList, chapterQuota);
            scope.addAll(ids);
            actualErrorPool += ids.size();
        }
        log.info("Scope 生成 [避坑指南]: count={}", actualErrorPool);
        // 弹性名额: 避坑指南未用完的名额顺延到最新考点
        int errorOverflow = errorPoolQuota - actualErrorPool;

        // ===== 梯队 3: 最新考点 (Fresh Blood) =====
        int newPoolQuota = scopeConfig.getNewPoolQuota() + errorOverflow; // 300 + overflow
        int actualNewPool = 0;
        for (Chapter ch : chapters) {
            double w = ch.getWeight() != null ? ch.getWeight() : (100.0 / chapters.size());
            int chapterQuota = (int) Math.round(newPoolQuota * (w / totalWeight));
            if (chapterQuota <= 0) continue;

            List<Long> excludeList = new ArrayList<>(scope);
            List<Long> ids = questionMapper.findNewByChapter(subjectId, ch.getId(), excludeList, chapterQuota);
            scope.addAll(ids);
            actualNewPool += ids.size();
        }
        log.info("Scope 生成 [最新考点]: count={}", actualNewPool);

        // ===== 梯队 4: 智能补齐 / 冷启动兜底 (Smart Fill) =====
        int remaining = targetTotal - scope.size();
        if (remaining > 0) {
            for (Chapter ch : chapters) {
                if (scope.size() >= targetTotal) break;
                double w = ch.getWeight() != null ? ch.getWeight() : (100.0 / chapters.size());
                int chapterQuota = (int) Math.round(remaining * (w / totalWeight));
                if (chapterQuota <= 0) chapterQuota = 1;

                List<Long> excludeList = new ArrayList<>(scope);
                List<Long> ids = questionMapper.findRandomByChapter(subjectId, ch.getId(), excludeList, chapterQuota);
                scope.addAll(ids);
            }
        }

        log.info("Scope 生成完成: userId={}, subjectId={}, total={} (目标={})",
                userId, subjectId, scope.size(), targetTotal);

        // 写入 Redis Set + 设置动态 TTL (design.md §7: daysLeft + 3 天)
        if (!scope.isEmpty()) {
            String[] values = scope.stream().map(String::valueOf).toArray(String[]::new);
            long ttlHours = resolveScopeTtlHours(userId, subjectId);
            stringRedisTemplate.delete(key); // 先清旧数据保证原子替换
            stringRedisTemplate.opsForSet().add(key, values);
            stringRedisTemplate.expire(key, ttlHours, TimeUnit.HOURS);
        }
    }

    long resolveScopeTtlHours(Long userId, Long subjectId) {
        long fallbackHours = Math.max(1L, properties.getScope().getFallbackTtlHours());
        int extraDays = Math.max(0, properties.getScope().getExtraTtlDays());

        try {
            UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
            if (learning == null || com.ruoyi.common.util.CompatUtils.isBlank(learning.getExamDate())) {
                return fallbackHours;
            }

            java.time.LocalDate examDate = java.time.LocalDate.parse(learning.getExamDate());
            long daysLeft = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), examDate);
            if (daysLeft < 0) {
                return fallbackHours;
            }

            long ttlDays = Math.max(1L, daysLeft + extraDays);
            return TimeUnit.DAYS.toHours(ttlDays);
        } catch (Exception e) {
            log.debug("Scope TTL 回退到默认值, userId={}, subjectId={}", userId, subjectId, e);
            return fallbackHours;
        }
    }

    @Override
    public void clearScope(Long userId, Long subjectId) {
        String key = scopeKey(userId, subjectId);
        stringRedisTemplate.delete(key);
        log.info("Scope 已清除 (Redis DEL): userId={}, subjectId={}", userId, subjectId);
    }
}
