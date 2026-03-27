package com.ruoyi.system.service.impl;

import com.ruoyi.common.constant.StudyConstant;
import com.ruoyi.framework.config.StudyAlgorithmProperties;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.domain.Subject;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.domain.UserRecord;
import com.ruoyi.system.domain.dto.AnswerSubmitDTO;
import com.ruoyi.system.domain.dto.QuestionBatchDTO;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.domain.vo.StudySubmitVO;
import com.ruoyi.system.mapper.AppUserMapper;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.SubjectMapper;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import com.ruoyi.system.service.IPredictionService;
import com.ruoyi.system.service.IScopeService;
import com.ruoyi.system.service.IStudyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * C端学习服务实现
 * 实现 design.md §2.1 间隔重复 + §2.2 Scope选题 + §2.4 反作弊 + §2.7 题库浏览器
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class StudyServiceImpl implements IStudyService {

    private final QuestionMapper questionMapper;
    private final UserRecordMapper userRecordMapper;
    private final ChapterMapper chapterMapper;
    private final IPredictionService predictionService;
    private final UserLearningMapper userLearningMapper;
    private final SubjectMapper subjectMapper;
    private final AppUserMapper appUserMapper;
    private final StudyAlgorithmProperties studyAlgorithmProperties;
    private final IScopeService scopeService;
    private final StringRedisTemplate stringRedisTemplate;

    // =========================== 批量抽题 ===========================

    @Override
    public List<QuestionVO> fetchBatch(Long userId, QuestionBatchDTO dto) {
        Long subjectId = dto.getSubjectId();
        int defaultBatchSize = studyAlgorithmProperties.getBatch().getDefaultSize();
        int batchSize = dto.getSize() != null ? dto.getSize() : defaultBatchSize;
        List<Long> excludeIds = dto.getExcludeIds() != null ? dto.getExcludeIds() : Collections.emptyList();
        long now = System.currentTimeMillis();

        // P1-7: Panic Mode 检测 (design.md §2.8 紧急救援降级)
        // daysLeft < 2 且完成度极低 → 自动丢弃 difficulty <= 1 的简单题, 赌概率只推重点
        boolean panicMode = false;
        Double daysLeft = dto.getDaysLeft();
        if (daysLeft == null) {
            try {
                UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
                if (learning != null && learning.getExamDate() != null && !learning.getExamDate().isEmpty()) {
                    java.time.LocalDate examDate = java.time.LocalDate.parse(learning.getExamDate());
                    daysLeft = (double) java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), examDate);
                }
            } catch (Exception e) {
                log.debug("Panic Mode: 无法解析考试日期, userId={}", userId);
            }
        }
        if (daysLeft != null && daysLeft < 2.0) {
            // 进一步检查完成度: 若进度 < 50% 则触发 Panic
            UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
            double progress = (learning != null && learning.getProgressRate() != null) ? learning.getProgressRate() : 0;
            if (progress < 50.0) {
                panicMode = true;
                log.info("Panic Mode 触发: userId={}, subjectId={}, daysLeft={}, progress={}%",
                        userId, subjectId, daysLeft, progress);
            }
        }

        // P0: 获取或生成个人 Scope (design.md §2.2)
        // B-AUDIT-1: 动态检测二战状态 — 若存在归档记录则说明已执行过 resetExam, 应以 isRetake=true 生成 Scope
        // 使二战复仇者梯队(携带上次高错题)被正确触发
        boolean isRetake = userRecordMapper.countArchivedRecords(userId, subjectId) > 0;
        Set<Long> userScope = scopeService.getOrGenerateScope(userId, subjectId, isRetake);

        Set<Long> result = new LinkedHashSet<>();

        // 1. 高优插队: 必做押题 (design.md §2.2 高优插队机制, 无视 Scope 限制)
        List<Long> mustDoIds = questionMapper.findMustDoIds(subjectId, excludeIds);
        Set<Long> doneIds = new HashSet<>(userRecordMapper.selectDoneQuestionIds(userId, subjectId));
        for (Long mid : mustDoIds) {
            if (!doneIds.contains(mid) && !excludeIds.contains(mid)) {
                result.add(mid);
            }
        }

        // 2. 复习危重题 (design.md §3.2: 10道)
        int reviewQuota = Math.min(studyAlgorithmProperties.getBatch().getReviewCount(), batchSize);
        List<Long> allExclude = new ArrayList<>(excludeIds);
        allExclude.addAll(result);
        List<Long> reviewIds = userRecordMapper.selectReviewQuestionIds(userId, subjectId, now, reviewQuota, allExclude);
        result.addAll(reviewIds);

        // 3. 加权新题 — 仅从 Scope 内抽取 (design.md §2.5: 按章节权重+难度配比)
        //    P1-7: Panic Mode 时调用 fetchPanicQuestions 替代正常选题
        int newQuota = Math.min(studyAlgorithmProperties.getBatch().getNewCount(), batchSize - result.size());
        if (newQuota > 0) {
            allExclude = new ArrayList<>(excludeIds);
            allExclude.addAll(result);
            allExclude.addAll(doneIds);
            List<Long> newIds;
            if (panicMode) {
                // Panic Mode: 只抽 difficulty >= 2 的题
                newIds = fetchPanicQuestions(subjectId, allExclude, newQuota, userScope);
            } else {
                newIds = fetchNewQuestionsByWeight(subjectId, allExclude, newQuota, userScope);
            }
            result.addAll(newIds);
        }

        // 4. 其他填充 — 仅从 Scope 内抽取
        int remaining = batchSize - result.size();
        if (remaining > 0) {
            allExclude = new ArrayList<>(excludeIds);
            allExclude.addAll(result);
            allExclude.addAll(doneIds);
            List<Long> fillIds = fetchFillQuestions(subjectId, allExclude, remaining, userScope);
            result.addAll(fillIds);
        }

        if (result.isEmpty()) {
            return Collections.emptyList();
        }

        // 5. 查询题目详情 + 组装 UserState
        List<Question> questions = questionMapper.selectQuestionsByIds(new ArrayList<>(result));
        return assembleQuestionVOs(userId, questions);
    }

    /**
     * 按章节权重 + 难度三三制分配新题 (design.md §2.5)
     * P0: 仅从 Scope 内抽取
     * P1: 30% 基础(diff 0-1) + 50% 进阶(diff 2) + 20% 挑战(diff 3)
     */
    private List<Long> fetchNewQuestionsByWeight(Long subjectId, List<Long> excludeIds, int total, Set<Long> scope) {
        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        double totalWeight = chapters.stream().mapToDouble(c -> c.getWeight() != null ? c.getWeight() : 0).sum();
        if (totalWeight <= 0) totalWeight = chapters.size(); // 等权兜底

        // P1: 难度三三制配比
        int basicQuota = (int) Math.round(total * 0.30);    // 30% 基础 (diff 0-1)
        int advanceQuota = (int) Math.round(total * 0.50);   // 50% 进阶 (diff 2)
        int hardQuota = total - basicQuota - advanceQuota;    // 20% 挑战 (diff 3)

        // 构建 Scope 过滤列表 (仅在 Scope 内抽题)
        List<Long> scopeFilterIds = new ArrayList<>(scope);

        List<Long> result = new ArrayList<>();

        // 按难度层级依次抽取
        int[][] diffTiers = {{0, 1, basicQuota}, {2, 2, advanceQuota}, {3, 3, hardQuota}};
        for (int[] tier : diffTiers) {
            int tierQuota = tier[2];
            if (tierQuota <= 0) continue;
            for (Chapter ch : chapters) {
                double w = ch.getWeight() != null ? ch.getWeight() : (100.0 / chapters.size());
                int chQuota = (int) Math.round(tierQuota * (w / totalWeight));
                if (chQuota <= 0) continue;
                List<Long> ids = questionMapper.findRandomByChapterInScope(
                        subjectId, ch.getId(), excludeIds, scopeFilterIds,
                        tier[0], tier[1], chQuota);
                result.addAll(ids);
                excludeIds = new ArrayList<>(excludeIds);
                excludeIds.addAll(ids);
            }
        }

        // 如果按难度层级抽不够, 从 Scope 内随机补齐 (忽略难度)
        if (result.size() < total) {
            int need = total - result.size();
            List<Long> fallbackExclude = new ArrayList<>(excludeIds);
            fallbackExclude.addAll(result);
            for (Chapter ch : chapters) {
                if (need <= 0) break;
                List<Long> ids = questionMapper.findRandomByChapter(subjectId, ch.getId(), fallbackExclude, need);
                // 过滤仅保留 Scope 内的
                ids = ids.stream().filter(scope::contains).collect(java.util.stream.Collectors.toList());
                result.addAll(ids);
                fallbackExclude.addAll(ids);
                need -= ids.size();
            }
        }

        return result;
    }

    /**
     * P1-7: Panic Mode 紧急救援 — 只抽 difficulty >= 2 的重点题
     * design.md §2.8: daysLeft < 2 时自动丢弃 difficulty <= 1 的简单题
     * 按章节权重从 Scope 内抽取 difficulty 2-3 的题
     */
    private List<Long> fetchPanicQuestions(Long subjectId, List<Long> excludeIds, int total, Set<Long> scope) {
        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        double totalWeight = chapters.stream().mapToDouble(c -> c.getWeight() != null ? c.getWeight() : 0).sum();
        if (totalWeight <= 0) totalWeight = chapters.size();

        List<Long> scopeFilterIds = new ArrayList<>(scope);
        List<Long> result = new ArrayList<>();

        // Panic Mode: 只抽 difficulty 2(困难) 和 3(地狱), 跳过 0(简单) 和 1(普通)
        for (Chapter ch : chapters) {
            if (result.size() >= total) break;
            double w = ch.getWeight() != null ? ch.getWeight() : (100.0 / chapters.size());
            int chQuota = (int) Math.round(total * (w / totalWeight));
            if (chQuota <= 0) chQuota = 1;
            int need = Math.min(chQuota, total - result.size());

            List<Long> ids = questionMapper.findRandomByChapterInScope(
                    subjectId, ch.getId(), excludeIds, scopeFilterIds,
                    2, 3, need); // diffMin=2, diffMax=3
            result.addAll(ids);
            excludeIds = new ArrayList<>(excludeIds);
            excludeIds.addAll(ids);
        }

        // 如果 difficulty 2-3 不够, 退而求其次补齐 difficulty 1 的
        if (result.size() < total) {
            int need = total - result.size();
            List<Long> fallbackExclude = new ArrayList<>(excludeIds);
            fallbackExclude.addAll(result);
            for (Chapter ch : chapters) {
                if (need <= 0) break;
                List<Long> ids = questionMapper.findRandomByChapterInScope(
                        subjectId, ch.getId(), fallbackExclude, scopeFilterIds,
                        1, 1, need);
                result.addAll(ids);
                fallbackExclude.addAll(ids);
                need -= ids.size();
            }
        }

        log.info("Panic Mode 选题完成: 共 {} 道 (均为 difficulty>=2 优先)", result.size());
        return result;
    }

    /**
     * 普通随机填充 — 仅从 Scope 内抽取
     */
    private List<Long> fetchFillQuestions(Long subjectId, List<Long> excludeIds, int limit, Set<Long> scope) {
        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        List<Long> result = new ArrayList<>();
        for (Chapter ch : chapters) {
            if (result.size() >= limit) break;
            int need = limit - result.size();
            List<Long> ids = questionMapper.findRandomByChapter(subjectId, ch.getId(), excludeIds, need);
            // 过滤仅保留 Scope 内的
            ids = ids.stream().filter(scope::contains).collect(java.util.stream.Collectors.toList());
            result.addAll(ids);
            excludeIds = new ArrayList<>(excludeIds);
            excludeIds.addAll(ids);
        }
        return result;
    }

    /**
     * 组装 QuestionVO 列表 (附带 UserState)
     * P1: 批量查询 UserRecord, 消除 N+1
     */
    private List<QuestionVO> assembleQuestionVOs(Long userId, List<Question> questions) {
        if (questions.isEmpty()) return Collections.emptyList();

        // P1: 一次性批量查询所有题目的用户记录 → O(1) Map 查找
        List<Long> questionIds = questions.stream().map(Question::getId).collect(Collectors.toList());
        List<UserRecord> records = userRecordMapper.selectByUserAndQuestionIds(userId, questionIds);
        Map<Long, UserRecord> recordMap = records.stream()
                .collect(Collectors.toMap(UserRecord::getQuestionId, r -> r, (a, b) -> a));

        return questions.stream().map(q -> {
            QuestionVO vo = new QuestionVO();
            vo.setId(q.getId());
            vo.setCourseId(q.getCourseId());
            vo.setSubjectId(q.getSubjectId());
            vo.setChapterId(q.getChapterId());
            vo.setContent(q.getContent());
            vo.setOptions(q.getOptions());
            vo.setDifficulty(q.getDifficulty());
            vo.setIsMustDo(q.getIsMustDo());
            vo.setAnswer(q.getAnswer());
            vo.setAnalysis(q.getAnalysis());
            vo.setReference(q.getReference());
            vo.setMinDurationMs(q.getMinDurationMs());

            // 附带用户状态快照 (从 Map 中 O(1) 查找)
            UserRecord record = recordMap.get(q.getId());
            QuestionVO.UserStateVO state = new QuestionVO.UserStateVO();
            if (record == null) {
                state.setIsNew(true);
                state.setLapses(0);
                state.setLearningStep(0);
                state.setIsMastered(false);
            } else {
                state.setIsNew(false);
                state.setLapses(record.getLapses() != null ? record.getLapses() : 0);
                state.setLearningStep(record.getLearningStep() != null ? record.getLearningStep() : 0);
                state.setIsMastered(Boolean.TRUE.equals(record.getIsMastered()));
            }
            vo.setUserState(state);
            return vo;
        }).collect(Collectors.toList());
    }

    // =========================== 提交答案 ===========================

    /**
     * Redis 幂等 key 前缀 + TTL 5 分钟
     * design.md §7: 幂等键 userId:courseId:questionId:clientSubmitId
     */
    private static final String IDEMPOTENT_KEY_PREFIX = "idempotent:";
    private static final long IDEMPOTENT_TTL_SECONDS = 300; // 5 min

    @Override
    @Transactional(rollbackFor = Exception.class)
    public StudySubmitVO submitAnswer(Long userId, Long subjectId, AnswerSubmitDTO dto) {
        // P0-6: clientSubmitId 幂等检查 — Redis SETNX + TTL, 防止网络重试导致重复入库
        String clientSubmitId = dto.getClientSubmitId();
        if (!com.ruoyi.common.util.CompatUtils.isBlank(clientSubmitId)) {
            String redisKey = IDEMPOTENT_KEY_PREFIX + clientSubmitId;
            Boolean absent = stringRedisTemplate.opsForValue()
                    .setIfAbsent(redisKey, "1", java.time.Duration.ofSeconds(IDEMPOTENT_TTL_SECONDS));
            if (!Boolean.TRUE.equals(absent)) {
                log.info("幂等拦截 (Redis): clientSubmitId={}, userId={}", clientSubmitId, userId);
                StudySubmitVO vo = new StudySubmitVO();
                vo.setIsFirstAttempt(false);
                vo.setCheated(false);
                return vo;
            }
        }

        // design.md §4.2: readonly 拒止
        if (Boolean.TRUE.equals(dto.getReadonly())) {
            StudySubmitVO vo = new StudySubmitVO();
            vo.setIsFirstAttempt(false);
            vo.setCheated(false);
            return vo;
        }

        Long questionId = dto.getQuestionId();
        int score = dto.getScore();
        long durationMs = dto.getDuration();

        // 查询题目
        Question question = questionMapper.selectQuestionById(questionId);
        if (question == null) {
            throw new IllegalArgumentException("题目不存在: " + questionId);
        }

        // 查找已有记录
        UserRecord record = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, questionId);
        boolean isFirstAttempt = (record == null);

        if (record == null) {
            record = new UserRecord();
            record.setUserId(userId);
            record.setQuestionId(questionId);
            record.setSubjectId(subjectId);
            record.setChapterId(question.getChapterId());
            record.setCourseId(question.getCourseId());
            record.setIntervalDays(0.0);
            record.setNextReview(0L);
            record.setLapses(0);
            record.setIsMastered(false);
            record.setLearningStep(0);
            record.setScheduleVersion("v1");
            record.setMode("practice");
        }

        record.setUserAnswer(dto.getUserAnswer());
        record.setIsCorrect(score > 0);
        record.setDurationMs(durationMs);

        Subject subject = subjectMapper.selectSubjectById(subjectId);
        String subjectCode = subject != null ? subject.getCode() : null;
        StudyAlgorithmProperties.AntiCheatResolved antiCheatConfig =
                studyAlgorithmProperties.resolveAntiCheat(userId, subjectCode);

        // ======== 反作弊检测 (design.md §2.4) ========
        boolean antiCheatEnabled = isAntiCheatEnabled(userId, subjectCode, antiCheatConfig);
        Double oldAvgSpeed = antiCheatEnabled ? appUserMapper.selectAvgSpeedMs(userId) : null;
        boolean cheated = false;
        if (antiCheatEnabled) {
            Integer minDuration = question.getMinDurationMs();
            boolean underPhysical = minDuration != null && durationMs < minDuration;
            boolean underPersonal = oldAvgSpeed != null
                    && durationMs < oldAvgSpeed * antiCheatConfig.getSpeedAnomalyRatio();
            cheated = underPhysical || underPersonal;
        }

        // ======== 计算距考试剩余天数 (design.md §2.1 考前动态压缩) ========
        Double daysLeft = null;
        try {
            UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);
            if (learning != null && learning.getExamDate() != null && !learning.getExamDate().isEmpty()) {
                java.time.LocalDate examDate = java.time.LocalDate.parse(learning.getExamDate());
                long diffMs = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), examDate);
                daysLeft = (double) diffMs;
            }
        } catch (Exception e) {
            log.debug("无法解析考试日期, 跳过考前压缩, userId={}", userId);
        }

        // ======== 间隔重复算法 (design.md §2.1) ========
        calculateNextReview(record, question, score, daysLeft, durationMs);

        // 持久化
        if (isFirstAttempt) {
            try {
                userRecordMapper.insertRecord(record);
            } catch (DuplicateKeyException ex) {
                UserRecord exist = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, questionId);
                if (exist != null) {
                    record.setId(exist.getId());
                    isFirstAttempt = false;
                    userRecordMapper.updateRecord(record);
                } else {
                    throw ex;
                }
            }
        } else {
            userRecordMapper.updateRecord(record);
        }

        if (antiCheatEnabled && !cheated) {
            double alpha = antiCheatConfig.getEmaAlpha();
            double newAvg = oldAvgSpeed == null
                    ? durationMs
                    : (durationMs * alpha) + (oldAvgSpeed * (1.0 - alpha));
            appUserMapper.updateAvgSpeedMs(userId, newAvg);
        }

        // 首刷且非作弊 → 更新全局统计 (design.md §2.4)
        if (isFirstAttempt && !cheated) {
            int errDelta = score == StudyConstant.SCORE_WRONG ? 1 : 0;
            questionMapper.increaseStats(questionId, 1, errDelta);
        }

        // 构建返回
        StudySubmitVO vo = new StudySubmitVO();
        vo.setIsFirstAttempt(isFirstAttempt);
        vo.setNextReview(record.getNextReview());
        vo.setIntervalDays(record.getIntervalDays());
        vo.setIsMastered(record.getIsMastered());
        vo.setCheated(cheated);

        // design.md §2.3: 首刷且非作弊 → 异步更新预测分 (P1: 不阻塞主流程)
        if (isFirstAttempt && !cheated) {
            try {
                predictionService.updatePredictionAsync(userId, subjectId);
                // 返回当前缓存的预测分 (异步更新后下次请求可见最新值)
                vo.setPredictedScore(predictionService.getPrediction(userId, subjectId));
            } catch (Exception e) {
                log.warn("预测分更新失败, userId={}, subjectId={}", userId, subjectId, e);
            }
        }

        return vo;
    }

    /**
     * 间隔重复核心算法
     * design.md §2.1: calculateNextReview 完整实现
     */
    private void calculateNextReview(UserRecord record, Question question, int score,
                                      Double daysLeft, long durationMs) {
        long now = System.currentTimeMillis();
        double safeDaysLeft = (daysLeft != null && daysLeft > 0) ? daysLeft : 999.0;

        if (score == StudyConstant.SCORE_WRONG) {
            // 答错 → 1分钟内重现
            record.setIntervalDays(StudyConstant.WRONG_INTERVAL);
            record.setLearningStep(1);
            record.setLapses((record.getLapses() != null ? record.getLapses() : 0) + 1);
        } else {
            if (record.getLearningStep() != null && record.getLearningStep() == 1) {
                // 刚纠错完答对 → 6小时
                record.setIntervalDays(StudyConstant.CORRECTION_INTERVAL);
                record.setLearningStep(0);
            } else {
                if (score == StudyConstant.SCORE_CORRECT) {
                    // 正常正确 → 动态倍率
                    double multiplier = studyAlgorithmProperties.getSpacedRepetition().getBaseMultiplier();

                    // 历史罚时: 错得越多, 倍率越低
                    int lapses = record.getLapses() != null ? record.getLapses() : 0;
                    multiplier -= (lapses * 0.1);

                    // 难度补偿
                    int diff = (question.getDifficulty() != null) ? question.getDifficulty() : 1;
                    multiplier -= (Math.max(0, Math.min(3, diff)) * 0.05);

                    // 耗时反馈
                    if (durationMs > studyAlgorithmProperties.getSpacedRepetition().getDurationSlowMs()) multiplier -= 0.1;
                    else if (durationMs < studyAlgorithmProperties.getSpacedRepetition().getDurationFastMs()) multiplier += 0.1;

                    // 限制边界
                    multiplier = Math.max(studyAlgorithmProperties.getSpacedRepetition().getMultiplierMin(),
                            Math.min(studyAlgorithmProperties.getSpacedRepetition().getMultiplierMax(), multiplier));
                    double currentInterval = record.getIntervalDays() != null ? record.getIntervalDays() : 0;
                    // B-P1-6: 首次答对时 baseInterval 根据难度动态调整, 不再固定为 1 天
                    double baseInterval;
                    if (currentInterval <= 0) {
                        // 首次答对: 难度越高, 初始间隔越短, 促使尽早复习
                        // diff=0→1.5天, diff=1→1.0天, diff=2→0.5天, diff=3→0.25天
                        baseInterval = Math.max(0.25, 1.5 - (diff * 0.5));
                    } else {
                        baseInterval = currentInterval;
                    }
                    record.setIntervalDays(Math.max(0.25, baseInterval * multiplier));
                }
                if (score == StudyConstant.SCORE_MASTERED) {
                    // 秒懂 → 永久移出
                    record.setIsMastered(true);
                }
            }
        }

        // 考前动态压缩
        int step = record.getLearningStep() != null ? record.getLearningStep() : 0;
        if (step == 0 && !Boolean.TRUE.equals(record.getIsMastered())
                && record.getIntervalDays() > safeDaysLeft && safeDaysLeft > 0.5 && safeDaysLeft != 999.0) {
            record.setIntervalDays(Math.max(0.5, safeDaysLeft - 0.5));
        }

        record.setNextReview(now + (long) (record.getIntervalDays() * StudyConstant.ONE_DAY_MS));
    }

    // =========================== 撤销秒懂 ===========================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void undoMastered(Long userId, Long questionId) {
        long nextReview = System.currentTimeMillis() + (long) (StudyConstant.CORRECTION_INTERVAL * StudyConstant.ONE_DAY_MS);
        int rows = userRecordMapper.undoMastered(userId, questionId, nextReview);
        if (rows == 0) {
            throw new IllegalArgumentException("未找到可撤销的记录");
        }
    }

    // =========================== 题库浏览器 (design.md §2.7) ===========================

    @Override
    public Map<String, Object> browseQuestions(Long userId, Long subjectId, Long chapterId,
                                                Integer difficulty, String status, int page, int pageSize) {
        // 根据 status 筛选出对应的题目ID集
        List<Long> questionIds = null;
        if (status != null && !status.isEmpty()) {
            switch (status) {
                case "mastered":
                    questionIds = userRecordMapper.selectMasteredQuestionIds(userId, subjectId);
                    break;
                case "learning":
                    questionIds = userRecordMapper.selectLearningQuestionIds(userId, subjectId);
                    break;
                case "new":
                    // "new" = 不在已做题列表中 → 反向: 获取所有已做过的, 在SQL中用 NOT IN
                    // 这里用 null questionIds 但后续需要特殊处理
                    List<Long> doneIds = userRecordMapper.selectDoneQuestionIds(userId, subjectId);
                    // 对 "new" 状态, 我们需要查 NOT IN doneIds 的题
                    // 通过传入负向 questionIds 标记处理, 改为直接使用 findRandomByChapter 风格查询
                    // 简化方案: 在此层用 Java 过滤
                    Set<Long> doneSet = new HashSet<>(doneIds);

                    int offset = (page - 1) * pageSize;
                    // 一次性查全量ID再内存分页 (V1 适用于万题级别, V2 可优化)
                    List<Long> allNewIds = new ArrayList<>();
                    // 查该科目所有上架题ID
                    List<Question> allQ = questionMapper.selectQuestionList(subjectId, difficulty, 1, null);
                    for (Question q : allQ) {
                        if (chapterId != null && !chapterId.equals(q.getChapterId())) continue;
                        if (!doneSet.contains(q.getId())) {
                            allNewIds.add(q.getId());
                        }
                    }

                    int total = allNewIds.size();
                    int fromIdx = Math.min(offset, total);
                    int toIdx = Math.min(offset + pageSize, total);
                    List<Long> pageIds = allNewIds.subList(fromIdx, toIdx);

                    Map<String, Object> newResult = new HashMap<>();
                    if (pageIds.isEmpty()) {
                        newResult.put("list", Collections.emptyList());
                    } else {
                        List<Question> questions = questionMapper.selectQuestionsByIds(pageIds);
                        newResult.put("list", assembleQuestionVOs(userId, questions));
                    }
                    newResult.put("total", total);
                    newResult.put("page", page);
                    newResult.put("pageSize", pageSize);
                    return newResult;
                default:
                    break;
            }
        }

        // 对 mastered/learning/null(全部): 统一走 SQL 分页
        if (questionIds != null && questionIds.isEmpty()) {
            Map<String, Object> emptyResult = new HashMap<>();
            emptyResult.put("list", Collections.emptyList());
            emptyResult.put("total", 0);
            emptyResult.put("page", page);
            emptyResult.put("pageSize", pageSize);
            return emptyResult;
        }

        int offset = (page - 1) * pageSize;
        int total = questionMapper.countExplorerList(subjectId, chapterId, questionIds);
        List<Question> questions = questionMapper.selectExplorerList(subjectId, chapterId, difficulty,
                questionIds, pageSize, offset);

        Map<String, Object> result = new HashMap<>();
        result.put("list", assembleQuestionVOs(userId, questions));
        result.put("total", total);
        result.put("page", page);
        result.put("pageSize", pageSize);
        return result;
    }

    private boolean isAntiCheatEnabled(Long userId, String subjectCode,
                                       StudyAlgorithmProperties.AntiCheatResolved antiCheat) {
        if (!antiCheat.isEnabled()) {
            return false;
        }
        int groupRatio = Math.max(0, Math.min(100, antiCheat.getGroupRatio()));
        if (groupRatio == 0) {
            return false;
        }
        long bucket = Math.floorMod(userId, 100);
        if (bucket >= groupRatio) {
            return false;
        }
        List<String> whitelist = antiCheat.getSubjectWhitelist();
        if (whitelist == null || whitelist.isEmpty()) {
            return true;
        }
        if (com.ruoyi.common.util.CompatUtils.isBlank(subjectCode)) {
            return false;
        }
        for (String code : whitelist) {
            if (code != null && code.equalsIgnoreCase(subjectCode)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<Map<String, Object>> getQuestionsByIds(Long userId, List<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return new ArrayList<>();
        }

        // B-P1-1: 批量查询替代逐条查询，消除 N+1
        List<Question> questions = questionMapper.selectQuestionsByIds(questionIds);

        // B-P0-2: 调用 assembleQuestionVOs 并转为 Map 列表以保持接口兼容
        List<QuestionVO> vos = assembleQuestionVOs(userId, questions);
        List<Map<String, Object>> result = new ArrayList<>();
        for (QuestionVO vo : vos) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", vo.getId());
            item.put("content", vo.getContent());
            item.put("options", vo.getOptions());
            item.put("answer", vo.getAnswer());
            item.put("analysis", vo.getAnalysis());
            item.put("difficulty", vo.getDifficulty());
            item.put("chapterId", vo.getChapterId());
            item.put("subjectId", vo.getSubjectId());
            item.put("userState", vo.getUserState());
            result.add(item);
        }
        return result;
    }

    // =========================== B-P1-7: 仪表盘业务逻辑下沉 ===========================

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardData(Long userId, Long subjectId) {
        // 查询科目信息
        Subject subject = subjectMapper.selectSubjectById(subjectId);

        // 查询用户学习概况
        UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, subjectId);

        // 查询做题统计
        List<Long> doneIds = userRecordMapper.selectDoneQuestionIds(userId, subjectId);
        List<Long> masteredIds = userRecordMapper.selectMasteredQuestionIds(userId, subjectId);

        // 查询待复习题数 (nextReview <= now)
        long now = System.currentTimeMillis();
        int dueCount = userRecordMapper.countDueQuestions(userId, subjectId, now);

        // 构建前端期望的嵌套结构
        Map<String, Object> subjectInfo = new HashMap<>();
        if (subject != null) {
            subjectInfo.put("name", subject.getName());
            subjectInfo.put("coverImage", subject.getCoverUrl());
        }

        int totalQ = subject != null && subject.getTotalQuestions() != null ? subject.getTotalQuestions() : 1000;

        Map<String, Object> studyInfo = new HashMap<>();
        studyInfo.put("masteredCount", masteredIds.size());
        studyInfo.put("totalCount", totalQ);
        studyInfo.put("examDate", learning != null ? learning.getExamDate() : null);

        Map<String, Object> planInfo = new HashMap<>();
        planInfo.put("dueCount", dueCount);
        planInfo.put("newCount", Math.max(0, totalQ - doneIds.size()));

        Map<String, Object> predInfo = new HashMap<>();
        double predScore = learning != null && learning.getPredictedScore() != null ? learning.getPredictedScore() : 0;
        String predStatus = learning != null && learning.getPredictedStatus() != null ? learning.getPredictedStatus() : "risk";
        predInfo.put("score", predScore);
        predInfo.put("status", predStatus);
        // 生成预测分建议文案
        String advice;
        if (predScore >= 70) {
            advice = "预测通过！保持节奏，稳步冲刺！";
        } else if (predScore >= 50) {
            advice = "距离及格还差 " + (int) (70 - predScore) + " 分，继续加油！";
        } else if (predScore > 0) {
            advice = "未通过！距离及格还差 " + (int) (70 - predScore) + " 分，重点突击薄弱章节！";
        } else {
            advice = "暂无预测分，请多刷题";
        }
        predInfo.put("advice", advice);

        Map<String, Object> data = new HashMap<>();
        data.put("subject", subjectInfo);
        data.put("study", studyInfo);
        data.put("plan", planInfo);
        data.put("prediction", predInfo);

        return data;
    }
}
