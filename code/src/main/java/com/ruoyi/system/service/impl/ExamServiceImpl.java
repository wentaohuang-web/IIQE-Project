package com.ruoyi.system.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.system.domain.*;
import com.ruoyi.system.domain.dto.ExamSubmitDTO;
import com.ruoyi.system.domain.vo.ExamResultVO;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.mapper.*;
import com.ruoyi.system.service.IExamService;
import com.ruoyi.system.service.IPredictionService;
import com.ruoyi.system.service.IScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import com.google.common.hash.BloomFilter;
import com.google.common.hash.Funnels;

/**
 * C端模考服务实现
 * design.md §2.6: 模考抽卷 + 数据回流
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ExamServiceImpl implements IExamService {

    private final QuestionMapper questionMapper;
    private final ChapterMapper chapterMapper;
    private final SubjectMapper subjectMapper;
    private final ExamRecordMapper examRecordMapper;
    private final UserRecordMapper userRecordMapper;
    private final ObjectMapper objectMapper;
    private final UserLearningMapper userLearningMapper;
    private final IPredictionService predictionService;
    private final IScopeService scopeService;

    // P2 M11: 模考防重 BloomFilter 缓存 (按 userId:subjectId 隔离)
    // B-P1-2: 使用 String key 避免数值碰撞
    // B-P1-3: 限制缓存大小防止内存泄漏
    private static final int MAX_BLOOM_CACHE_SIZE = 500;
    private final Map<String, BloomFilter<Long>> mockExamBloomFilters = new ConcurrentHashMap<>();

    // P2 M11: 预热的模考存根缓存 mock_stubs
    private static final int MAX_STUBS_CACHE_SIZE = 500;
    private static final int PREHEAT_STUBS_PER_USER = 3;
    private static final int PREHEAT_USER_SUBJECT_LIMIT = 200;
    private final Map<String, Deque<List<QuestionVO>>> mockStubsCache = new ConcurrentHashMap<>();

    /**
     * 重建模考布隆过滤器
     */
    private BloomFilter<Long> getOrRebuildBloomFilter(Long userId, Long subjectId) {
        // 每个用户每科建立一个独立的防重集合
        // 这里简化为简单按科目共享，真实场景可按 userId_subjectId 做键，
        // 或者在 generateMockExam 每次抽取时临时查已做题（原生逻辑已经做了过滤）
        // 但 M11 明确提出使用 BloomFilter。因此我们利用 BloomFilter 记录用户该科目做过的所有模考题。
        return mockExamBloomFilters.computeIfAbsent(userId + ":" + subjectId, k -> {
            // B-P1-3: 淘汰最老的 entry 防止无限增长
            if (mockExamBloomFilters.size() > MAX_BLOOM_CACHE_SIZE) {
                String oldestKey = mockExamBloomFilters.keySet().iterator().next();
                mockExamBloomFilters.remove(oldestKey);
            }
            BloomFilter<Long> filter = BloomFilter.create(
                    Funnels.longFunnel(),
                    2000, // 预期题库量
                    0.01  // 1%容错
            );
            // 查库预热
            List<Long> doneMockIds = userRecordMapper.selectDoneQuestionIds(userId, subjectId);
            for (Long id : doneMockIds) {
                filter.put(id);
            }
            return filter;
        });
    }

    @Override
    public List<QuestionVO> generateMockExam(Long userId, Long subjectId) {
        String cacheKey = userId + ":" + subjectId;
        Deque<List<QuestionVO>> preheatedStubs = mockStubsCache.get(cacheKey);
        if (preheatedStubs != null) {
            List<QuestionVO> stubPaper = preheatedStubs.pollFirst();
            if (stubPaper != null && !stubPaper.isEmpty()) {
                return stubPaper;
            }
        }

        BloomFilter<Long> filter = getOrRebuildBloomFilter(userId, subjectId);
        return buildMockExamPaper(userId, subjectId, filter);
    }

    private List<QuestionVO> buildMockExamPaper(Long userId, Long subjectId, BloomFilter<Long> filter) {
        Subject subject = subjectMapper.selectSubjectById(subjectId);
        if (subject == null) {
            throw new IllegalArgumentException("科目不存在: " + subjectId);
        }

        int totalQ = subject.getMockTotalQuestions() != null ? subject.getMockTotalQuestions() : 100;
        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        double totalWeight = chapters.stream().mapToDouble(c -> c.getWeight() != null ? c.getWeight() : 0).sum();
        if (totalWeight <= 0) totalWeight = chapters.size();

        // 已经做过的题优先排除 (design.md §2.6: 去重)
        // 结合 BloomFilter 进行双重保障
        Set<Long> doneIds = new HashSet<>(userRecordMapper.selectDoneQuestionIds(userId, subjectId));
        List<Long> allIds = new ArrayList<>();

        // 按章节权重分配题量(design.md §2.6: Round(总题量 * 章节权重%))
        for (Chapter ch : chapters) {
            double w = ch.getWeight() != null ? ch.getWeight() : (100.0 / chapters.size());
            int quota = (int) Math.round(totalQ * (w / totalWeight));
            if (quota <= 0) quota = 1;

            // 优先抽未做过的
            List<Long> exclude = new ArrayList<>(allIds);
            exclude.addAll(doneIds); // 先全过滤掉
            List<Long> ids = questionMapper.findRandomForMock(subjectId, ch.getId(), exclude, quota);
            
            // BloomFilter 校验（保险）
            List<Long> validIds = new ArrayList<>();
            for(Long id : ids) {
                if (!filter.mightContain(id) || !doneIds.contains(id)) {
                    validIds.add(id);
                    filter.put(id); // 抽取后立刻标记
                }
            }
            // 如果长度不够，则需要放宽条件补齐（复用旧题）
            if (validIds.size() < quota) {
                int needFill = quota - validIds.size();
                List<Long> fallbackExclude = new ArrayList<>(allIds);
                fallbackExclude.addAll(validIds);
                List<Long> fillIds = questionMapper.findRandomForMock(subjectId, ch.getId(), fallbackExclude, needFill);
                validIds.addAll(fillIds);
                for(Long id : fillIds) {
                    filter.put(id);
                }
            }

            allIds.addAll(validIds);
        }

        // 如果总量不足, 放宽去重约束补充
        if (allIds.size() < totalQ) {
            int need = totalQ - allIds.size();
            for (Chapter ch : chapters) {
                if (need <= 0) break;
                List<Long> ids = questionMapper.findRandomForMock(subjectId, ch.getId(), allIds, need);
                allIds.addAll(ids);
                need -= ids.size();
            }
        }

        if (allIds.isEmpty()) {
            return Collections.emptyList();
        }

        List<Question> questions = questionMapper.selectQuestionsByIds(allIds);
        // 洗牌模拟真实出卷
        Collections.shuffle(questions);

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
            vo.setUserState(null); // 模考不需要 userState
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public void preheatMockStubs() {
        List<Map<String, Object>> pairs = userLearningMapper.selectUserSubjectPairsForPreheat(PREHEAT_USER_SUBJECT_LIMIT);
        if (pairs == null || pairs.isEmpty()) {
            return;
        }
        int preheatedCount = 0;
        for (Map<String, Object> pair : pairs) {
            Long userId = pair.get("userId") == null ? null : Long.valueOf(pair.get("userId").toString());
            Long subjectId = pair.get("subjectId") == null ? null : Long.valueOf(pair.get("subjectId").toString());
            if (userId == null || subjectId == null) {
                continue;
            }
            String cacheKey = userId + ":" + subjectId;
            if (mockStubsCache.size() > MAX_STUBS_CACHE_SIZE && !mockStubsCache.containsKey(cacheKey)) {
                String oldestKey = mockStubsCache.keySet().iterator().next();
                mockStubsCache.remove(oldestKey);
            }
            Deque<List<QuestionVO>> queue = mockStubsCache.computeIfAbsent(cacheKey, k -> new ArrayDeque<>());
            BloomFilter<Long> filter = getOrRebuildBloomFilter(userId, subjectId);
            while (queue.size() < PREHEAT_STUBS_PER_USER) {
                List<QuestionVO> paper = buildMockExamPaper(userId, subjectId, filter);
                if (paper == null || paper.isEmpty()) {
                    break;
                }
                queue.addLast(paper);
                preheatedCount++;
            }
        }
        log.info("模考存根预热完成: preheatedCount={}, pairCount={}", preheatedCount, pairs.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamResultVO submitExam(Long userId, ExamSubmitDTO dto) {
        Long subjectId = dto.getSubjectId();
        List<ExamSubmitDTO.ExamAnswerItem> answers = dto.getAnswers();

        // P1-3: paperId 幂等检查, 防止重复提交
        String paperId = dto.getPaperId();
        if (!com.ruoyi.common.util.CompatUtils.isBlank(paperId) && examRecordMapper.existsByPaperId(paperId)) {
            log.warn("重复提交模考, paperId={}, userId={}", paperId, userId);
            throw new IllegalStateException("该试卷已提交, 请勿重复操作");
        }

        int totalQ = answers.size();
        int correctCount = 0;
        Map<Long, List<ExamSubmitDTO.ExamAnswerItem>> byChapter = new HashMap<>();

        // P1: 批量预取所有题目详情, 消除 N+1
        List<Long> allQuestionIds = answers.stream()
                .map(ExamSubmitDTO.ExamAnswerItem::getQuestionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        Map<Long, Question> questionMap = allQuestionIds.isEmpty()
                ? Collections.emptyMap()
                : questionMapper.selectQuestionsByIds(allQuestionIds).stream()
                        .collect(Collectors.toMap(Question::getId, q -> q, (a, b) -> a));

        for (ExamSubmitDTO.ExamAnswerItem item : answers) {
            if (Boolean.TRUE.equals(item.getIsCorrect())) {
                correctCount++;
            }

            // design.md §2.6: 模考错题注入日常复习流
            if (!Boolean.TRUE.equals(item.getIsCorrect())) {
                injectWrongToStudyFlow(userId, subjectId, item, questionMap);
            }

            // 按章节分组统计 (P1: 从 Map 中 O(1) 查找)
            Question q = questionMap.get(item.getQuestionId());
            if (q != null) {
                byChapter.computeIfAbsent(q.getChapterId(), k -> new ArrayList<>()).add(item);
            }
        }

        double score = totalQ > 0 ? (correctCount * 100.0 / totalQ) : 0;
        score = Math.round(score * 10) / 10.0;

        // 序列化试卷详情
        String detailsJson = null;
        try {
            detailsJson = objectMapper.writeValueAsString(answers);
        } catch (Exception e) {
            log.error("序列化模考详情失败", e);
        }

        // 存储模考记录
        ExamRecord examRecord = new ExamRecord();
        examRecord.setUserId(userId);
        examRecord.setSubjectId(subjectId);
        examRecord.setCourseId(subjectId); // B-P1-11: 设置 courseId，避免入库 NULL
        examRecord.setPaperId(paperId);
        examRecord.setScore(score);
        examRecord.setTotalQuestions(totalQ);
        examRecord.setCorrectCount(correctCount);
        examRecord.setDurationSeconds(dto.getDurationSeconds());
        examRecord.setQuestionDetails(detailsJson);
        examRecord.setPredictionVersion("v1");
        examRecordMapper.insertExamRecord(examRecord);

        // design.md §2.6: 模考成绩回流更新最佳分
        try {
            userLearningMapper.updateBestMockScore(userId, subjectId, score);
            // 同步更新预测分
            predictionService.updatePrediction(userId, subjectId);
        } catch (Exception e) {
            log.warn("模考成绩回流更新失败, userId={}", userId, e);
        }

        // 构建返回
        ExamResultVO result = new ExamResultVO();
        result.setExamId(examRecord.getId());
        result.setScore(score);
        result.setTotalQuestions(totalQ);
        result.setCorrectCount(correctCount);
        result.setDurationSeconds(dto.getDurationSeconds());

        // 章节统计
        List<ExamResultVO.ChapterStatVO> chapterStats = new ArrayList<>();
        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        Map<Long, String> chapterNames = chapters.stream().collect(Collectors.toMap(Chapter::getId, Chapter::getName));

        for (Map.Entry<Long, List<ExamSubmitDTO.ExamAnswerItem>> entry : byChapter.entrySet()) {
            ExamResultVO.ChapterStatVO stat = new ExamResultVO.ChapterStatVO();
            stat.setChapterId(entry.getKey());
            stat.setChapterName(chapterNames.getOrDefault(entry.getKey(), "未知章节"));
            List<ExamSubmitDTO.ExamAnswerItem> items = entry.getValue();
            stat.setTotal(items.size());
            int chCorrect = (int) items.stream().filter(i -> Boolean.TRUE.equals(i.getIsCorrect())).count();
            stat.setCorrect(chCorrect);
            stat.setCorrectRate(items.isEmpty() ? 0 : Math.round(chCorrect * 1000.0 / items.size()) / 10.0);
            chapterStats.add(stat);
        }
        result.setChapterStats(chapterStats);
        return result;
    }

    /**
     * design.md §2.6: 模考错题强制注入日常复习 (step=1)
     * P1: 使用预取的 questionMap, 消除 N+1
     */
    private void injectWrongToStudyFlow(Long userId, Long subjectId,
                                         ExamSubmitDTO.ExamAnswerItem item,
                                         Map<Long, Question> questionMap) {
        UserRecord record = userRecordMapper.selectByUserAndSubjectAndQuestion(userId, subjectId, item.getQuestionId());
        long now = System.currentTimeMillis();

        if (record == null) {
            Question q = questionMap.get(item.getQuestionId());
            record = new UserRecord();
            record.setUserId(userId);
            record.setQuestionId(item.getQuestionId());
            record.setSubjectId(subjectId);
            record.setChapterId(q != null ? q.getChapterId() : 0L);
            record.setCourseId(q != null ? q.getCourseId() : 0L);
            record.setUserAnswer(item.getUserAnswer());
            record.setIsCorrect(false);
            record.setDurationMs(item.getDurationMs());
            record.setMode("mock");
            record.setIntervalDays(1.0 / (24 * 60)); // 1分钟
            record.setNextReview(now + 60000);
            record.setLapses(1);
            record.setIsMastered(false);
            record.setLearningStep(1);
            record.setScheduleVersion("v1");
            userRecordMapper.insertRecord(record);
        } else {
            // 已有记录: 强制纳入纠错队列
            record.setLapses((record.getLapses() != null ? record.getLapses() : 0) + 1);
            record.setLearningStep(1);
            record.setIsMastered(false);
            record.setNextReview(now + 60000);
            record.setIntervalDays(1.0 / (24 * 60));
            userRecordMapper.updateRecord(record);
        }
    }

    @Override
    public List<ExamRecord> getExamHistory(Long userId, Long subjectId) {
        return examRecordMapper.selectByUser(userId, subjectId);
    }

    @Override
    public ExamRecord getExamDetail(Long examId) {
        ExamRecord record = examRecordMapper.selectById(examId);
        if (record == null) {
            throw new IllegalArgumentException("模考记录不存在: " + examId);
        }
        return record;
    }

    /**
     * 考试重置/二战 (design.md §3.5)
     * P1-5: 改为逻辑归档, 保留历史数据可供二战 Scope 生成
     * 1. 逻辑归档做题记录 (is_archived=1)
     * 2. 清空模考记录
     * 3. 重置学习概况 (预测分、进度、最佳分归零)
     * 4. 清除旧 Scope 缓存 + 预测分缓存, 触发二战 Scope 重建
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetExam(Long userId, Long subjectId) {
        log.info("考试重置(逻辑归档): userId={}, subjectId={}", userId, subjectId);

        // 1. P1-5: 逻辑归档做题记录 (保留数据, 二战 Scope 可读取 lapses 等字段)
        userRecordMapper.archiveByUserAndSubject(userId, subjectId);

        // 2. 清除模考记录
        examRecordMapper.deleteByUserAndSubject(userId, subjectId);

        // 3. 重置学习概况
        userLearningMapper.resetBySubject(userId, subjectId);

        // 4. 清除旧 Scope + 预测分 Redis 缓存 (design.md §3.5)
        scopeService.clearScope(userId, subjectId);
        predictionService.clearPredictionCache(userId, subjectId);
        mockStubsCache.remove(userId + ":" + subjectId);

        log.info("考试重置完成(逻辑归档): userId={}, subjectId={}", userId, subjectId);
    }
}
