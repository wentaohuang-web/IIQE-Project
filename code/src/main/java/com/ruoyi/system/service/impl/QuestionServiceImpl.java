package com.ruoyi.system.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.service.IQuestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.*;

/**
 * 题目管理 Service 实现
 * 修复项:
 * 1. options 使用 Jackson JSON 序列化 (修复 Map.toString() 问题)
 * 2. 难度阈值对齐 design.md §2.4: <15%→0, 15-40%→1, 40-70%→2, ≥70%→3
 * 3. 冷启动保护: attempts < 10 锁定为 1
 * 4. 导入时计算 min_duration_ms (design.md §2.4 反作弊)
 * 5. 修复 POI 5.x 弃用的 setCellType 调用
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class QuestionServiceImpl implements IQuestionService {

    private final QuestionMapper questionMapper;
    private final ObjectMapper objectMapper;

    @Override
    public List<Question> listQuestions(Long subjectId, Integer difficulty, Integer status, String keyword) {
        return questionMapper.selectQuestionList(subjectId, difficulty, status, keyword);
    }

    @Override
    public Question getQuestionById(Long id) {
        return questionMapper.selectQuestionById(id);
    }

    @Override
    public void saveQuestion(Question question) {
        if (question.getMinDurationMs() == null) {
            question.setMinDurationMs(calcMinDuration(question.getContent(), question.getOptions()));
        }
        if (question.getDifficultyVersion() == null) {
            question.setDifficultyVersion("v1");
        }
        questionMapper.insertQuestion(question);
    }

    @Override
    public void updateQuestion(Question question) {
        if (question.getMinDurationMs() == null) {
            question.setMinDurationMs(calcMinDuration(question.getContent(), question.getOptions()));
        }
        questionMapper.updateQuestion(question);
    }

    @Override
    public void deleteQuestion(Long id) {
        questionMapper.deleteQuestionById(id);
    }

    /**
     * 按 design.md §2.4 阈值重算全库难度
     * E = stats_errors / stats_attempts
     * E < 15% → 0, 15-40% → 1, 40-70% → 2, ≥70% → 3
     * 冷启动: attempts < 10 → 强制 1
     * P1-6: 按难度分组批量更新, 消除 N+1
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String recalculateDifficulty() {
        // B-P1-9: 只查 id, stats_attempts, stats_errors，避免加载 CLOB 字段浪费内存
        List<Question> questions = questionMapper.selectQuestionStatsOnly();
        int count = 0;
        Map<Integer, List<Long>> difficultyGroups = new HashMap<>();
        for (Question q : questions) {
            long attempts = q.getStatsAttempts() != null ? q.getStatsAttempts() : 0;
            long errors = q.getStatsErrors() != null ? q.getStatsErrors() : 0;
            int difficulty;

            if (attempts < 10) {
                difficulty = 1;
            } else {
                double errorRate = (double) errors / attempts;
                if (errorRate < 0.15) {
                    difficulty = 0;
                } else if (errorRate < 0.40) {
                    difficulty = 1;
                } else if (errorRate < 0.70) {
                    difficulty = 2;
                } else {
                    difficulty = 3;
                }
            }
            difficultyGroups.computeIfAbsent(difficulty, k -> new ArrayList<>()).add(q.getId());
            count++;
        }
        // P1-6: 按难度等级批量更新 (真正消除 N+1, 每个难度等级仅 1 条 SQL)
        for (Map.Entry<Integer, List<Long>> entry : difficultyGroups.entrySet()) {
            List<Long> ids = entry.getValue();
            if (!ids.isEmpty()) {
                questionMapper.batchUpdateDifficulty(ids, entry.getKey());
            }
        }
        return "已重算题目难度：" + count + " 条";
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String importQuestions(MultipartFile file, Long courseId, Long subjectId,
                                  Long defaultChapterId, String conflictPolicy) {
        int insert = 0, update = 0, skip = 0, fail = 0;
        List<String> errors = new ArrayList<>();
        boolean updateMode = "update".equalsIgnoreCase(conflictPolicy);

        try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) {
                throw new IllegalArgumentException("Excel为空");
            }
            Map<String, Integer> header = parseHeader(sheet.getRow(0));
            int contentCol = mustCol(header, "题目", "题干", "content");
            int answerCol = mustCol(header, "正确答案", "答案", "answer");
            int optionCol = findCol(header, "选项", "options", "选项JSON");
            int chapterCol = findCol(header, "章节ID", "chapterId", "章节");
            int analysisCol = findCol(header, "解析", "analysis");
            int diffCol = findCol(header, "难度", "difficulty");
            int mustDoCol = findCol(header, "是否押题", "isMustDo");
            int refCol = findCol(header, "参考", "reference", "参考章节");
            int aCol = findCol(header, "A", "选项A");
            int bCol = findCol(header, "B", "选项B");
            int cCol = findCol(header, "C", "选项C");
            int dCol = findCol(header, "D", "选项D");
            int eCol = findCol(header, "E", "选项E");
            int fCol = findCol(header, "F", "选项F");

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;
                try {
                    String content = cellValue(row, contentCol);
                    String answer = cellValue(row, answerCol);
                    if (isBlank(content) && isBlank(answer)) continue;
                    if (isBlank(content)) throw new IllegalArgumentException("题目为空");
                    if (isBlank(answer)) throw new IllegalArgumentException("答案为空");
                    Long chapterId = longOrDefault(cellValue(row, chapterCol), defaultChapterId);
                    if (chapterId == null) throw new IllegalArgumentException("章节为空");
                    String optionsJson = buildOptionsJson(row, optionCol, aCol, bCol, cCol, dCol, eCol, fCol);
                    if (isBlank(optionsJson)) throw new IllegalArgumentException("选项为空");
                    Integer difficulty = intOrDefault(cellValue(row, diffCol), 1);
                    Integer isMustDo = intOrDefault(cellValue(row, mustDoCol), 0);
                    String analysis = cellValue(row, analysisCol);
                    String reference = cellValue(row, refCol);

                    // design.md §2.4: 导入时计算 min_duration_ms
                    Integer minDuration = calcMinDuration(content.trim(), optionsJson);

                    // P1-4: 答案标签校验 — 确保 answer 存在于 options 的 label 集合中
                    validateAnswerInOptions(answer.trim(), optionsJson, i + 1);

                    List<Question> exists = questionMapper.findBySubjectAndChapterAndContent(subjectId, chapterId, content.trim());
                    if (exists.isEmpty()) {
                        Question q = new Question();
                        q.setCourseId(courseId);
                        q.setSubjectId(subjectId);
                        q.setChapterId(chapterId);
                        q.setContent(content.trim());
                        q.setOptions(optionsJson);
                        q.setAnswer(answer.trim());
                        q.setAnalysis(analysis);
                        q.setReference(reference);
                        q.setDifficulty(difficulty);
                        q.setMinDurationMs(minDuration);
                        q.setStatus(1);
                        q.setIsMustDo(isMustDo);
                        q.setDifficultyVersion("v1");
                        questionMapper.insertQuestion(q);
                        insert++;
                    } else if (updateMode) {
                        Question q = exists.get(0);
                        q.setCourseId(courseId);
                        q.setSubjectId(subjectId);
                        q.setChapterId(chapterId);
                        q.setContent(content.trim());
                        q.setOptions(optionsJson);
                        q.setAnswer(answer.trim());
                        q.setAnalysis(analysis);
                        q.setReference(reference);
                        q.setDifficulty(difficulty);
                        q.setMinDurationMs(minDuration);
                        q.setStatus(1);
                        q.setIsMustDo(isMustDo);
                        questionMapper.updateQuestion(q);
                        update++;
                    } else {
                        skip++;
                    }
                } catch (Exception ex) {
                    fail++;
                    errors.add("第" + (i + 1) + "行:" + ex.getMessage());
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("导入失败:" + ex.getMessage(), ex);
        }
        String detail = errors.isEmpty() ? "" : "；错误样例：" + String.join(" | ", errors.stream().limit(10).collect(java.util.stream.Collectors.toList()));
        return "导入完成：新增" + insert + "，更新" + update + "，跳过" + skip + "，失败" + fail + detail;
    }

    @Override
    public String exportQuestionsCsv(Long subjectId, Integer difficulty, Integer status, String keyword) {
        List<Question> list = listQuestions(subjectId, difficulty, status, keyword);
        // UTF-8 BOM for Excel compatibility
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("id,subjectId,chapterId,difficulty,status,isMustDo,content\n");
        for (Question q : list) {
            sb.append(q.getId()).append(",")
                    .append(q.getSubjectId()).append(",")
                    .append(q.getChapterId()).append(",")
                    .append(q.getDifficulty()).append(",")
                    .append(q.getStatus()).append(",")
                    .append(q.getIsMustDo()).append(",")
                    .append('"').append(q.getContent() == null ? "" : q.getContent().replace("\"", "\"\"")).append('"')
                    .append("\n");
        }
        return sb.toString();
    }

    // ======================== 私有工具方法 ========================

    /**
     * design.md §2.4: min_duration_ms = Min(800 + (总字数 / 10) * 1000, 3000)
     * 修复: 选项字数仅计算纯文本长度, 不计算 JSON 结构字符
     */
    /**
     * P1-4: 校验答案标签是否存在于选项 label 集合中
     * 支持单选(A)和多选(A,B) 格式
     */
    @SuppressWarnings("unchecked")
    private void validateAnswerInOptions(String answer, String optionsJson, int rowNum) {
        if (isBlank(answer) || isBlank(optionsJson)) return;
        try {
            List<Map<String, String>> opts = objectMapper.readValue(optionsJson, List.class);
            Set<String> labels = new HashSet<>();
            for (Object item : opts) {
                if (item instanceof Map) {
                    Object label = ((Map<?, ?>) item).get("label");
                    if (label != null) labels.add(label.toString().trim().toUpperCase());
                }
            }
            // 支持 "A" / "A,B" / "A, B" 等多选格式
            String[] parts = answer.split("[,，\\s]+");
            for (String part : parts) {
                if (!isBlank(part) && !labels.contains(part.trim().toUpperCase())) {
                    throw new IllegalArgumentException(
                            "第" + rowNum + "行答案'" + part.trim() + "'不在选项标签" + labels + "中");
                }
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.warn("答案校验跳过: 选项JSON解析失败, row={}", rowNum, e);
        }
    }

    /**
     * design.md §2.4: min_duration_ms = Min(800 + (总字数 / 10) * 1000, 3000)
     * 通过 Jackson 反序列化精确提取选项纯文本长度, 避免 JSON 结构字符干扰字数统计
     */
    @SuppressWarnings("unchecked")
    private Integer calcMinDuration(String content, String optionsJson) {
        int contentLen = content == null ? 0 : content.length();
        int optionsLen = 0;
        if (optionsJson != null && !isBlank(optionsJson)) {
            try {
                List<Map<String, String>> opts = objectMapper.readValue(optionsJson, List.class);
                for (Object item : opts) {
                    if (item instanceof Map) {
                        Object val = ((Map<?, ?>) item).get("content");
                        if (val != null) optionsLen += val.toString().length();
                    }
                }
            } catch (Exception e) {
                // JSON 解析失败时降级: 粗略去除结构字符
                String pureText = optionsJson.replaceAll("[\\[\\]{}\",:]+", "")
                        .replace("label", "").replace("content", "");
                optionsLen = pureText.trim().length();
            }
        }
        int totalChars = contentLen + optionsLen;
        int ms = (int) Math.min(800 + (totalChars / 10.0) * 1000, 3000);
        return ms;
    }

    /**
     * 使用 Jackson 将选项构建为合法 JSON (修复原来 Map.toString() 的问题)
     */
    private String buildOptionsJson(Row row, int optionCol, int aCol, int bCol, int cCol, int dCol, int eCol, int fCol) {
        String option = cellValue(row, optionCol);
        if (!isBlank(option)) return option;

        List<Map<String, String>> opts = new ArrayList<>();
        putOpt(opts, "A", cellValue(row, aCol));
        putOpt(opts, "B", cellValue(row, bCol));
        putOpt(opts, "C", cellValue(row, cCol));
        putOpt(opts, "D", cellValue(row, dCol));
        putOpt(opts, "E", cellValue(row, eCol));
        putOpt(opts, "F", cellValue(row, fCol));

        if (opts.isEmpty()) return null;
        try {
            return objectMapper.writeValueAsString(opts);
        } catch (JsonProcessingException e) {
            log.error("选项JSON序列化失败", e);
            return null;
        }
    }

    private void putOpt(List<Map<String, String>> opts, String label, String val) {
        if (!isBlank(val)) {
            Map<String, String> item = new HashMap<String, String>();
            item.put("label", label);
            item.put("content", val);
            opts.add(item);
        }
    }

    /**
     * POI 5.x 兼容的读取单元格值方法 (不使用已弃用的 setCellType)
     */
    private String cellValue(Row row, int col) {
        if (col < 0 || row == null) return null;
        Cell cell = row.getCell(col);
        if (cell == null) return null;
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                double d = cell.getNumericCellValue();
                return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try {
                    return cell.getStringCellValue().trim();
                } catch (Exception e) {
                    return String.valueOf(cell.getNumericCellValue());
                }
            default:
                return null;
        }
    }

    private Map<String, Integer> parseHeader(Row row) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < row.getLastCellNum(); i++) {
            String v = cellValue(row, i);
            if (!isBlank(v)) map.put(v.trim(), i);
        }
        return map;
    }

    private int mustCol(Map<String, Integer> map, String... keys) {
        int c = findCol(map, keys);
        if (c < 0) throw new IllegalArgumentException("缺少列：" + Arrays.toString(keys));
        return c;
    }

    private int findCol(Map<String, Integer> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key)) return map.get(key);
        }
        return -1;
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private Integer intOrDefault(String o, Integer d) {
        if (isBlank(o)) return d;
        try { return Integer.parseInt(o); } catch (Exception e) { return d; }
    }

    private Long longOrDefault(String o, Long d) {
        if (isBlank(o)) return d;
        String s = o.trim();
        try {
            return Long.parseLong(s);
        } catch (Exception ignored) {
        }
        try {
            double v = Double.parseDouble(s);
            if (Double.isFinite(v) && Math.abs(v - Math.rint(v)) < 1e-9) {
                return (long) Math.rint(v);
            }
        } catch (Exception ignored) {
        }
        return d;
    }
}
