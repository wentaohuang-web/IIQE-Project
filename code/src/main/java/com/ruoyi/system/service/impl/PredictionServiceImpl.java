package com.ruoyi.system.service.impl;

import com.ruoyi.framework.config.StudyAlgorithmProperties;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.IPredictionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 预测分服务实现
 * design.md §2.3: PredictedScore = Σ(ChapterWeight_i × MasteryRate_i)
 *
 * V1.5 实现: Redis 读缓存 + DB 持久化双写
 * - 写路径: 先写 DB (sys_user_learning) → 再写 Redis (score:{userId}:{subjectId})
 * - 读路径: 先查 Redis → miss 时 fallback 到 DB → 回填 Redis
 * - 重置路径: resetExam 时 DEL Redis key + reset DB
 *
 * 注: sys_user_learning 仍为数据主源 (存 progressRate/status/bestMockScore 等),
 *     Redis 仅缓存 predictedScore 热点值, 减少高频读 DB 压力
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PredictionServiceImpl implements IPredictionService {

    private final UserRecordMapper userRecordMapper;
    private final ChapterMapper chapterMapper;
    private final UserLearningMapper userLearningMapper;
    private final StudyAlgorithmProperties studyAlgorithmProperties;
    private final StringRedisTemplate stringRedisTemplate;

    /** design.md §2.3: Redis key 格式 score:{userId}:{subjectId} */
    private static final String SCORE_KEY_PREFIX = "score:";
    /** 预测分缓存 TTL: 7 天 (与考试周期匹配, 避免长期残留) */
    private static final long SCORE_TTL_DAYS = 7;

    /**
     * P1: 异步预测分更新 (design.md §2.3 + 参考代码 @Async)
     * 不阻塞 submitAnswer 主流程
     */
    @Override
    @Async
    public void updatePredictionAsync(Long userId, Long subjectId) {
        try {
            updatePrediction(userId, subjectId);
        } catch (Exception e) {
            log.warn("异步预测分更新失败, userId={}, subjectId={}", userId, subjectId, e);
        }
    }

    @Override
    public double updatePrediction(Long userId, Long subjectId) {
        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        double totalWeight = chapters.stream()
                .mapToDouble(c -> c.getWeight() != null ? c.getWeight() : 0)
                .sum();
        if (totalWeight <= 0) totalWeight = chapters.size() * 10.0;

        List<Map<String, Object>> stats = userRecordMapper.selectChapterStats(userId, subjectId);

        double totalScore = 0;
        for (Chapter ch : chapters) {
            double weight = (ch.getWeight() != null ? ch.getWeight() : 0) / totalWeight;

            // 查找该章节的答题统计
            int totalQ = 0;
            int passedCount = 0;
            for (Map<String, Object> stat : stats) {
                Object chId = stat.get("chapterId");
                if (chId != null && Long.valueOf(chId.toString()).equals(ch.getId())) {
                    totalQ = ((Number) stat.getOrDefault("totalQuestions", 0)).intValue();
                    passedCount = ((Number) stat.getOrDefault("passedCount", 0)).intValue();
                    break;
                }
            }

            if (totalQ == 0) continue;

            double masteryRate = (double) passedCount / totalQ;

            // design.md §2.3: 小样本惩罚 (本章刷题<5题时按比例打折)
            int minSample = studyAlgorithmProperties.getPrediction().getMinSampleSize();
            if (totalQ < minSample) {
                masteryRate = masteryRate * ((double) totalQ / minSample);
            }

            totalScore += weight * masteryRate * 100;
        }

        // 保留1位小数
        double newScore = Math.round(totalScore * 10) / 10.0;

        // design.md §2.3: 平滑防抖 ±2.0 滑动阶梯限制
        double oldScore = getPrediction(userId, subjectId);
        if (oldScore > 0) {
            double maxDelta = studyAlgorithmProperties.getPrediction().getMaxDeltaPerSubmit();
            if (newScore - oldScore > maxDelta) {
                newScore = oldScore + maxDelta;
            } else if (oldScore - newScore > maxDelta) {
                newScore = oldScore - maxDelta;
            }
            newScore = Math.round(newScore * 10) / 10.0;
        }

        // 持久化: 先写 DB, 再同步 Redis (design.md §7 双写一致性)
        persistPrediction(userId, subjectId, newScore);

        return newScore;
    }

    @Override
    public double getPrediction(Long userId, Long subjectId) {
        // 1. 先查 Redis 缓存
        String key = SCORE_KEY_PREFIX + userId + ":" + subjectId;
        try {
            String cached = stringRedisTemplate.opsForValue().get(key);
            if (cached != null) {
                return Double.parseDouble(cached);
            }
        } catch (Exception e) {
            log.debug("Redis 读取预测分失败, fallback DB: userId={}", userId);
        }

        // 2. Redis miss → 查 DB
        UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
        double score = 0;
        if (learning != null && learning.getPredictedScore() != null) {
            score = learning.getPredictedScore();
        }

        // 3. 回填 Redis (仅当有有效值时)
        if (score > 0) {
            try {
                stringRedisTemplate.opsForValue().set(key, String.valueOf(score), SCORE_TTL_DAYS, TimeUnit.DAYS);
            } catch (Exception e) {
                log.debug("Redis 回填预测分失败: userId={}", userId);
            }
        }

        return score;
    }

    /**
     * 清除预测分 Redis 缓存 (用于考试重置/二战)
     */
    @Override
    public void clearPredictionCache(Long userId, Long subjectId) {
        String key = SCORE_KEY_PREFIX + userId + ":" + subjectId;
        try {
            stringRedisTemplate.delete(key);
            log.info("预测分缓存已清除 (Redis DEL): userId={}, subjectId={}", userId, subjectId);
        } catch (Exception e) {
            log.warn("清除预测分 Redis 缓存失败: userId={}", userId, e);
        }
    }

    private void persistPrediction(Long userId, Long subjectId, double score) {
        // 更新 sys_user_learning 预测分、状态和进度率
        String status;
        if (score >= 70) {
            status = "pass";
        } else if (score >= 50) {
            status = "warning";
        } else {
            status = "risk";
        }

        // B-P1-4: 计算并同步更新 progress_rate (做题进度率)
        double progressRate = 0;
        try {
            int doneCount = userRecordMapper.countDoneQuestions(userId, subjectId);
            // Scope 目标 1000 题，进度 = 已做/目标*100
            progressRate = Math.min(100.0, Math.round(doneCount * 1000.0 / 1000) / 10.0);
        } catch (Exception e) {
            log.debug("计算进度率失败, userId={}", userId);
        }

        userLearningMapper.updatePredictionAndProgress(userId, subjectId, score, status, progressRate);

        // 同步写入 Redis 缓存 (design.md §7: 先 MySQL 后 Redis)
        String key = SCORE_KEY_PREFIX + userId + ":" + subjectId;
        try {
            stringRedisTemplate.opsForValue().set(key, String.valueOf(score), SCORE_TTL_DAYS, TimeUnit.DAYS);
        } catch (Exception e) {
            log.warn("Redis 写入预测分失败, DB 已持久化无需回滚: userId={}", userId, e);
        }
    }
}
