package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.DailyLimitExceededException;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.ExamRecord;
import com.ruoyi.system.domain.UserLearning;
import com.ruoyi.system.domain.dto.ExamSubmitDTO;
import com.ruoyi.system.mapper.UserLearningMapper;
import com.ruoyi.system.domain.vo.ExamResultVO;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.service.IExamService;
import com.ruoyi.system.service.IStudyLimitService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * C端模考接口
 * design.md §2.6 + §3.3 全真模考
 */
@RestController
@RequestMapping("/api/exam")
@RequiredArgsConstructor
public class ExamController {

    private final IExamService examService;
    private final IStudyLimitService studyLimitService;
    private final com.ruoyi.system.mapper.SubjectMapper subjectMapper;
    private final UserLearningMapper userLearningMapper;

    /**
     * 生成模考卷
     * P0-2: 同时注册 /generate 和 /paper 两个路由
     * P1-9: 模考前校验每日限额 (与 StudyController 对齐)
     *
     * 前端 exam.js 传 courseId (实为 subjectId), 后端两个参数都接受:
     *   GET /api/exam/paper?courseId=1  或  GET /api/exam/generate?subjectId=1
     *
     * 返回结构 (匹配前端 exam.js 解析逻辑):
     *   { code:200, data: { questions:[...], durationMinutes:120, passScore:60 } }
     */
    @GetMapping({"/generate", "/paper"})
    public AjaxResult generate(@RequestParam(required = false) Long subjectId,
                               @RequestParam(required = false) Long courseId) {
        Long userId = SecurityUtils.getUserId();
        // 前端传 courseId, 后端兼容映射
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "subjectId 或 courseId 不能为空");
        }
        // P1-9: 模考每日限额校验
        if (!studyLimitService.checkDailyLimit(userId)) {
            throw new DailyLimitExceededException("体验额度已用尽，升级 VIP 可无限模考");
        }
        List<QuestionVO> paper = examService.generateMockExam(userId, effectiveSubjectId);

        // 查询科目配置, 返回 durationMinutes + passScore 供前端消费
        com.ruoyi.system.domain.Subject subject = subjectMapper.selectSubjectById(effectiveSubjectId);
        Map<String, Object> result = new HashMap<>();
        result.put("questions", paper);
        result.put("durationMinutes", subject != null && subject.getMockDurationMinutes() != null
                ? subject.getMockDurationMinutes() : 120);
        result.put("passScore", 60); // design.md 默认及格线
        return AjaxResult.success(result);
    }

    /**
     * 提交模考结果
     */
    @PostMapping("/submit")
    public AjaxResult submit(@Valid @RequestBody ExamSubmitDTO dto) {
        Long userId = SecurityUtils.getUserId();
        ExamResultVO result = examService.submitExam(userId, dto);
        return AjaxResult.success(result);
    }

    /**
     * 模考历史列表
     */
    @GetMapping("/history")
    public AjaxResult history(@RequestParam(required = false) Long subjectId) {
        Long userId = SecurityUtils.getUserId();
        List<ExamRecord> list = examService.getExamHistory(userId, subjectId);
        return AjaxResult.success(list);
    }

    /**
     * 模考详情 (试卷溯源)
     * design.md §6.3: GET /api/admin/exam/{examId}/details
     */
    @GetMapping("/{examId}/detail")
    public AjaxResult detail(@PathVariable Long examId) {
        Long userId = SecurityUtils.getUserId();
        com.ruoyi.system.domain.ExamRecord record = examService.getExamDetail(examId);
        if (!record.getUserId().equals(userId)) {
            return AjaxResult.error(403, "无权查看该模考记录");
        }
        return AjaxResult.success(record);
    }

    /**
     * 考试重置/二战周期 (design.md §3.5)
     * 清除该科目的全部学习记录、模考记录、预测分，进入新一轮备考
     * 前端 course.js: post('/api/exam/reset', { courseId }) — JSON body
     * 兼容 query param 和 JSON body 两种传参方式
     */
    @PostMapping("/reset")
    public AjaxResult reset(@RequestParam(required = false) Long subjectId,
                            @RequestParam(required = false) Long courseId,
                            @RequestBody(required = false) Map<String, Object> body) {
        Long userId = SecurityUtils.getUserId();
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        // 兼容 JSON body 传参
        if (effectiveSubjectId == null && body != null) {
            if (body.get("subjectId") != null) {
                effectiveSubjectId = Long.valueOf(body.get("subjectId").toString());
            } else if (body.get("courseId") != null) {
                effectiveSubjectId = Long.valueOf(body.get("courseId").toString());
            }
        }
        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "subjectId 或 courseId 不能为空");
        }
        examService.resetExam(userId, effectiveSubjectId);
        return AjaxResult.success("考试已重置，可开启新一轮备考");
    }

    /**
     * 设置考试日期
     * 兼容当前小程序路径: POST /api/exam/learning/setExamDate
     */
    @PostMapping("/learning/setExamDate")
    public AjaxResult setExamDate(@RequestParam(required = false) Long subjectId,
                                  @RequestParam(required = false) Long courseId,
                                  @RequestParam(required = false) String subjectCode,
                                  @RequestParam(required = false) String examDate,
                                  @RequestBody(required = false) Map<String, Object> body) {
        Long userId = SecurityUtils.getUserId();

        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        String effectiveSubjectCode = subjectCode;
        String effectiveExamDate = examDate;

        if (body != null) {
            if (effectiveSubjectId == null) {
                Object bodySubjectId = body.get("subjectId");
                Object bodyCourseId = body.get("courseId");
                if (bodySubjectId != null) {
                    effectiveSubjectId = Long.valueOf(bodySubjectId.toString());
                } else if (bodyCourseId != null) {
                    effectiveSubjectId = Long.valueOf(bodyCourseId.toString());
                }
            }
            if ((effectiveSubjectCode == null || effectiveSubjectCode.isEmpty()) && body.get("subjectCode") != null) {
                effectiveSubjectCode = body.get("subjectCode").toString();
            }
            if ((effectiveExamDate == null || effectiveExamDate.isEmpty()) && body.get("examDate") != null) {
                effectiveExamDate = body.get("examDate").toString();
            }
        }

        if (effectiveSubjectId == null && effectiveSubjectCode != null && !effectiveSubjectCode.isEmpty()) {
            com.ruoyi.system.domain.Subject subject = subjectMapper.selectSubjectByCode(effectiveSubjectCode);
            if (subject != null) {
                effectiveSubjectId = subject.getId();
            }
        }

        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "subjectId / courseId / subjectCode 至少传一个");
        }
        if (effectiveExamDate == null || effectiveExamDate.isEmpty()) {
            return AjaxResult.error(400, "examDate 不能为空");
        }

        try {
            LocalDate.parse(effectiveExamDate);
        } catch (Exception ex) {
            return AjaxResult.error(400, "examDate 格式错误，应为 yyyy-MM-dd");
        }

        UserLearning learning = userLearningMapper.selectByUserAndSubject(userId, effectiveSubjectId);
        if (learning == null) {
            userLearningMapper.insertLearning(userId, effectiveSubjectId, effectiveExamDate);
        } else {
            userLearningMapper.updateExamDate(userId, effectiveSubjectId, effectiveExamDate);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("subjectId", effectiveSubjectId);
        result.put("examDate", effectiveExamDate);
        return AjaxResult.success(result);
    }
}
