package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.DailyLimitExceededException;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.dto.AnswerSubmitDTO;
import com.ruoyi.system.domain.dto.QuestionBatchDTO;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.domain.vo.StudySubmitVO;
import com.ruoyi.system.service.IStudyLimitService;
import com.ruoyi.system.service.IStudyService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * C端学习接口
 * design.md §3.2 动态刷题闭环 + §6.1 + §6.2
 * P0: 集成每日限额校验
 */
@RestController
@RequestMapping("/api/study")
@RequiredArgsConstructor
public class StudyController {

    private final IStudyService studyService;
    private final IStudyLimitService studyLimitService;
    private final com.ruoyi.system.mapper.SubjectMapper subjectMapper;

    /**
     * 获取混合组卷
     * design.md §6.1: POST /api/study/batch (原生路由)
     * P0: 拉取前校验每日限额
     */
    @PostMapping("/batch")
    public AjaxResult fetchBatch(@Valid @RequestBody QuestionBatchDTO dto) {
        Long userId = SecurityUtils.getUserId();
        // P0: 每日限额前置校验 (不消耗)
        if (!studyLimitService.checkDailyLimit(userId)) {
            throw new DailyLimitExceededException("体验额度已用尽，升级 VIP 可无限刷题");
        }
        List<QuestionVO> list = studyService.fetchBatch(userId, dto);
        return AjaxResult.success(list);
    }

    /**
     * P0-1: GET /api/questions/batch 兼容别名
     * 前端 study.js 调用 GET /api/questions/batch?courseId=xx&limit=20&excludeIds=...
     * 此接口将 GET query params 转为 QuestionBatchDTO 后委托给 fetchBatch 逻辑
     * 注意: 此接口注册在 /api/study 前缀下, 需额外的 RequestMapping 覆盖
     */

    /**
     * 提交答题结果
     * design.md §6.2: POST /api/study/submit
     * P0-8: subjectId 已迁移至 AnswerSubmitDTO body, 不再从 @RequestParam 获取
     * P0: 提交时消耗每日限额
     */
    @PostMapping("/submit")
    public AjaxResult submit(@Valid @RequestBody AnswerSubmitDTO dto) {
        Long userId = SecurityUtils.getUserId();
        // P0: 提交时消耗+检查限额 (原子操作)
        if (!studyLimitService.incrementAndCheckDailyLimit(userId)) {
            throw new DailyLimitExceededException("体验额度已用尽，升级 VIP 可无限刷题");
        }
        StudySubmitVO result = studyService.submitAnswer(userId, dto.getSubjectId(), dto);
        // 附带剩余额度供前端 study.js 同步本地计数
        result.setRemainingQuota(studyLimitService.getRemainingQuota(userId));
        return AjaxResult.success(result);
    }

    /**
     * 撤销秒懂 (后悔药)
     * design.md §3.2.4: POST /api/study/undo
     * 前端 study.js 通过 post body 传 { questionId }, 后端兼容 query param 和 body
     */
    @PostMapping("/undo")
    public AjaxResult undoMastered(@RequestParam(required = false) Long questionId,
                                   @RequestBody(required = false) Map<String, Long> body) {
        Long userId = SecurityUtils.getUserId();
        Long effectiveQuestionId = questionId;
        if (effectiveQuestionId == null && body != null) {
            effectiveQuestionId = body.get("questionId");
        }
        if (effectiveQuestionId == null) {
            return AjaxResult.error(400, "questionId 不能为空");
        }
        studyService.undoMastered(userId, effectiveQuestionId);
        return AjaxResult.success("已撤销秒懂标记");
    }

    /**
     * P1-4: 批量补偿上传 (离线重试队列合并)
     * 前端 app.js flushRetryQueue() 和 study.js retrySubmitFromQueue() 的批量上传入口
     * design.md §3.2: 离线 → 在线的断点续传
     */
    @PostMapping("/submitBatch")
    public AjaxResult submitBatch(@RequestBody List<AnswerSubmitDTO> dtoList) {
        Long userId = SecurityUtils.getUserId();
        int successCount = 0;
        int skipCount = 0;
        for (AnswerSubmitDTO dto : dtoList) {
            try {
                if (dto.getSubjectId() == null) {
                    skipCount++;
                    continue;
                }
                studyService.submitAnswer(userId, dto.getSubjectId(), dto);
                successCount++;
            } catch (Exception e) {
                skipCount++;
            }
        }
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("success", successCount);
        result.put("skipped", skipCount);
        return AjaxResult.success(result);
    }

    /**
     * 学习仪表盘 (course.js 调用)
     * 前端 course.js: GET /study/dashboard?subjectCode=p1
     * 实际请求路径: /api/study/dashboard (baseUrl 已含 /api 前缀)
     * 兼容 subjectCode(String) / subjectId(Long) / courseId(Long) 三种参数
     *
     * 返回嵌套结构 (匹配前端 processDashboardData 期望):
     * {
     *   subject: { name, coverImage, syllabusUrl, textbookUrl, notesUrl },
     *   study: { masteredCount, totalCount, examDate },
     *   plan: { dueCount, newCount },
     *   prediction: { score, status, advice }
     * }
     */
    @GetMapping("/dashboard")
    public AjaxResult dashboard(@RequestParam(required = false) Long subjectId,
                                @RequestParam(required = false) Long courseId,
                                @RequestParam(required = false) String subjectCode) {
        Long userId = SecurityUtils.getUserId();

        // 前端传 subjectCode(如 'p1'), 需解析为 subjectId
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        if (effectiveSubjectId == null && subjectCode != null && !subjectCode.isEmpty()) {
            com.ruoyi.system.domain.Subject subject = subjectMapper.selectSubjectByCode(subjectCode);
            if (subject != null) {
                effectiveSubjectId = subject.getId();
            }
        }
        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "subjectId / courseId / subjectCode 至少传一个");
        }

        // B-P1-7: 业务逻辑下沉到 Service 层
        Map<String, Object> data = studyService.getDashboardData(userId, effectiveSubjectId);
        return AjaxResult.success(data);
    }
}
