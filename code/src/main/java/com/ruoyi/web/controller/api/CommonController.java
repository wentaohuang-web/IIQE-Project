package com.ruoyi.web.controller.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.util.CompatUtils;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.Chapter;
import com.ruoyi.system.domain.Course;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.domain.QuestionReport;
import com.ruoyi.system.domain.Subject;
import com.ruoyi.system.domain.Goods;
import com.ruoyi.system.mapper.ChapterMapper;
import com.ruoyi.system.mapper.CourseMapper;
import com.ruoyi.system.mapper.GoodsMapper;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.QuestionReportMapper;
import com.ruoyi.system.mapper.SubjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * P1-2 + P1-3: C端公共接口 (无需登录 / 可匿名访问)
 * 前端 index.js / course.js 调用:
 *   GET /common/home          → 首页数据
 *   GET /common/subject/info  → 科目详情 (含模考配置)
 *   GET /common/subject/chapters → 章节列表
 */
@RestController
@RequestMapping("/common")
@RequiredArgsConstructor
public class CommonController {

    private final CourseMapper courseMapper;
    private final SubjectMapper subjectMapper;
    private final ChapterMapper chapterMapper;
    private final QuestionMapper questionMapper;
    private final QuestionReportMapper questionReportMapper;
    private final GoodsMapper goodsMapper;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * P1-2: 首页数据
     * 返回课程列表 + 公告等首页展示所需信息
     */
    @GetMapping("/home")
    public AjaxResult home() {
        List<Course> courses = courseMapper.selectCourseList(null).stream()
            .filter(this::isActive)
            .collect(Collectors.toList());
        List<Subject> subjects = subjectMapper.selectSubjectList(null).stream()
            .filter(this::isActive)
            .collect(Collectors.toList());

        Map<String, Object> result = new HashMap<>();
        result.put("courses", courses);
        result.put("subjects", subjects);

        // 默认 Banner 配置
        Map<String, Object> banner = new HashMap<>();
        banner.put("imgUrl", "https://yuyukid.com/iiqe/images/banner.webp");
        result.put("banner", banner);

        // 默认公告配置
        Map<String, Object> notice = new HashMap<>();
        notice.put("text", "新功能上线：智能错题重排系统，助你考前提分！");
        notice.put("modalTitle", "系统公告");
        notice.put("modalIntro", "欢迎使用 IIQE 千题刷！");
        result.put("notice", notice);

        // 默认活动弹窗配置 (需登录才显示)
        Map<String, Object> activity = new HashMap<>();
        activity.put("id", "act001");
        activity.put("active", true);
        activity.put("audience", "LOGGED_ONLY");
        activity.put("popImgUrl", "https://yuyukid.com/images/ad/invite_pop.jpg");
        activity.put("btnText", "立即领取VIP");
        activity.put("link", "/pages/invite/invite");
        result.put("activity", activity);

        return AjaxResult.success(result);
    }

    /**
     * P1-3: 科目详情
     * 返回科目信息 (含模考总题量、时长、及格线等配置)
     */
    @GetMapping("/subject/info")
    public AjaxResult subjectInfo(@RequestParam(required = false) Long subjectId,
                                  @RequestParam(required = false) String code) {
        Subject subject = subjectId != null
                ? subjectMapper.selectSubjectById(subjectId)
                : (CompatUtils.isBlank(code) ? null : subjectMapper.selectSubjectByCode(code.toUpperCase()));
        if (subject == null || !isActive(subject)) {
            return AjaxResult.error(404, "科目不存在");
        }
        return AjaxResult.success(subject);
    }

    /**
     * P1-3: 章节列表
     * 前端 course.js 用于展示考纲目录
     */
    @GetMapping("/subject/chapters")
    public AjaxResult subjectChapters(@RequestParam Long subjectId) {
        List<Chapter> chapters = chapterMapper.selectChapterList(subjectId);
        return AjaxResult.success(chapters);
    }

    /**
     * P1-3: 按课程获取科目列表
     */
    @GetMapping("/course/subjects")
    public AjaxResult courseSubjects(@RequestParam Long courseId) {
        List<Subject> subjects = subjectMapper.selectSubjectList(courseId).stream()
                .filter(this::isActive)
                .collect(Collectors.toList());
        return AjaxResult.success(subjects);
    }

    @PostMapping("/goods")
    public AjaxResult goods() {
        List<Goods> goods = goodsMapper.selectActiveGoods();
        return AjaxResult.success(goods);
    }

    /**
     * P1-3: 批量获取题目详情
     * 给 dataLoader.preloadQuestions(...) 使用
     */
    @PostMapping("/question/batch")
    public AjaxResult questionBatch(@RequestBody(required = false) Map<String, Object> body) {
        Object idsObj = body == null ? null : body.get("ids");
        if (!(idsObj instanceof List) || ((List<?>) idsObj).isEmpty()) {
            return AjaxResult.success(Collections.emptyList());
        }
        List<?> rawIds = (List<?>) idsObj;

        List<Long> ids = rawIds.stream()
                .filter(Objects::nonNull)
                .map(item -> {
                    if (item instanceof Number) {
                        return ((Number) item).longValue();
                    }
                    try {
                        return Long.parseLong(String.valueOf(item));
                    } catch (NumberFormatException ignored) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());

        if (ids.isEmpty()) {
            return AjaxResult.success(Collections.emptyList());
        }

        Map<Long, Question> questionMap = questionMapper.selectQuestionsByIds(ids).stream()
                .filter(this::isActive)
                .collect(Collectors.toMap(Question::getId, question -> question, (left, right) -> left));

        List<Question> questions = ids.stream()
                .map(questionMap::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        return AjaxResult.success(questions);
    }

    /**
     * 反馈提交接口
     * 对齐 feedback.js 使用的 /common/question/create
     */
    @PostMapping("/question/create")
    public AjaxResult createFeedback(@RequestBody(required = false) Map<String, Object> body) {
        Long userId = SecurityUtils.getUserId();
        String question = trimToNull(body == null ? null : body.get("question"));
        if (question == null) {
            return AjaxResult.error(400, "question 不能为空");
        }

        QuestionReport report = new QuestionReport();
        report.setQuestionId(0L);
        report.setUserId(userId);
        report.setType("feedback");
        report.setContent(serializeFeedbackContent(question,
                trimToNull(body.get("remark")),
                normalizeImages(body.get("images"))));
        questionReportMapper.insertReport(report);
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("id", report.getId());
        return AjaxResult.success(result);
    }

    /**
     * 反馈历史列表
     * 对齐 feedback.js 使用的 /common/question/list
     */
    @PostMapping("/question/list")
    public AjaxResult feedbackList() {
        Long userId = SecurityUtils.getUserId();
        List<Map<String, Object>> results = questionReportMapper.selectUserReportList(userId, "feedback").stream()
                .map(this::toFeedbackItem)
                .collect(Collectors.toList());
        return AjaxResult.success(results);
    }

    private boolean isActive(Course course) {
        return course != null && Integer.valueOf(1).equals(course.getStatus());
    }

    private boolean isActive(Subject subject) {
        return subject != null && Integer.valueOf(1).equals(subject.getStatus());
    }

    private boolean isActive(Question question) {
        return question != null && Integer.valueOf(1).equals(question.getStatus());
    }

    private String trimToNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private List<String> normalizeImages(Object rawImages) {
        if (rawImages == null) {
            return Collections.emptyList();
        }
        if (rawImages instanceof String) {
            String normalized = ((String) rawImages).trim();
            if (normalized.isEmpty()) {
                return Collections.emptyList();
            }
            return Arrays.stream(normalized.split(","))
                    .map(String::trim)
                    .filter(item -> !item.isEmpty())
                    .collect(Collectors.toList());
        }
        if (rawImages instanceof Collection) {
            Collection<?> collection = (Collection<?>) rawImages;
            return collection.stream()
                    .filter(Objects::nonNull)
                    .map(String::valueOf)
                    .map(String::trim)
                    .filter(item -> !item.isEmpty())
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    private String serializeFeedbackContent(String question, String remark, List<String> images) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("question", question);
        if (remark != null) {
            payload.put("remark", remark);
        }
        if (!images.isEmpty()) {
            payload.put("images", images);
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(payload);
        } catch (Exception ex) {
            return question;
        }
    }

    private Map<String, Object> toFeedbackItem(QuestionReport report) {
        Map<String, Object> content = parseFeedbackContent(report.getContent());
        String answer = trimToNull(report.getResolveRemark());
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", report.getId());
        item.put("createTime", report.getCreateTime());
        item.put("question", content.getOrDefault("question", report.getContent()));
        item.put("quertion", content.getOrDefault("question", report.getContent()));
        item.put("remark", content.get("remark"));
        item.put("images", content.getOrDefault("images", Collections.emptyList()));
        item.put("answer", answer == null ? "" : answer);
        item.put("answter", answer == null ? "" : answer);
        item.put("status", "resolved".equalsIgnoreCase(report.getStatus()) ? "1" : "0");
        return item;
    }

    private Map<String, Object> parseFeedbackContent(String rawContent) {
        if (rawContent == null || rawContent.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            return OBJECT_MAPPER.readValue(rawContent, new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            Map<String, Object> fallback = new HashMap<String, Object>();
            fallback.put("question", rawContent);
            return fallback;
        }
    }
}
