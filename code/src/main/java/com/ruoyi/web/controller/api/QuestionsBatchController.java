package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.DailyLimitExceededException;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.dto.QuestionBatchDTO;
import com.ruoyi.system.domain.vo.QuestionVO;
import com.ruoyi.system.service.IStudyLimitService;
import com.ruoyi.system.service.IStudyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * P0-1: GET /api/questions/batch 兼容路由
 * 前端 study.js 调用 GET /api/questions/batch?courseId=xx&limit=20&excludeIds=...
 * 此 Controller 将 GET query params 转为 QuestionBatchDTO 后委托给 StudyService
 *
 * 独立 Controller 原因: 前端路由前缀为 /api/questions, 与 StudyController 的 /api/study 不同
 */
@RestController
@RequestMapping("/api/questions")
@RequiredArgsConstructor
public class QuestionsBatchController {

    private final IStudyService studyService;
    private final IStudyLimitService studyLimitService;

    /**
     * P0-1: GET /api/questions/batch
     * 兼容前端 study.js 的 GET 请求: get('/api/questions/batch', { action, courseId, limit, excludeIds, targetId })
     *
     * @param courseId   前端传 courseId, 后端映射为 subjectId (两者语义等价)
     * @param limit      每批数量
     * @param excludeIds 已有题目ID列表 (逗号分隔或数组)
     */
    @GetMapping("/batch")
    public AjaxResult fetchBatch(@RequestParam(required = false) Long courseId,
                                 @RequestParam(required = false) Long subjectId,
                                 @RequestParam(required = false) Integer limit,
                                 @RequestParam(required = false) Long targetId,
                                 @RequestParam(required = false) String action, // "init" or "preload"
                                 @RequestParam(required = false, value = "studyListIds") List<Long> studyListIds,
                                 @RequestParam(required = false) List<Long> excludeIds) {
        Long userId = SecurityUtils.getUserId();

        // P0: 每日限额前置校验
        if (!studyLimitService.checkDailyLimit(userId)) {
            throw new DailyLimitExceededException("体验额度已用尽，升级 VIP 可无限刷题");
        }

        // 当存在 targetId 和 studyListIds 时，按照特定的 ID 列表返回 (只读或特定范围模式)
        if (studyListIds != null && !studyListIds.isEmpty()) {
            return AjaxResult.success(studyService.getQuestionsByIds(userId, studyListIds));
        }

        // 前端传 courseId, 后端统一用 subjectId
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "courseId 或 subjectId 不能为空");
        }

        QuestionBatchDTO dto = new QuestionBatchDTO();
        dto.setSubjectId(effectiveSubjectId);
        dto.setSize(limit);
        dto.setExcludeIds(excludeIds);

        List<QuestionVO> list = studyService.fetchBatch(userId, dto);
        return AjaxResult.success(list);
    }
}
