package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.QuestionReport;
import com.ruoyi.system.domain.dto.QuestionReportDTO;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.QuestionReportMapper;
import com.ruoyi.system.service.IStudyService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * C端题目接口 (报错 + 题库浏览器)
 * design.md §2.7 题库浏览器 + §3.6 错题上报与熔断隔离
 */
@RestController
@RequestMapping("/api/questions")
@RequiredArgsConstructor
public class CQuestionController {

    private final QuestionReportMapper questionReportMapper;
    private final QuestionMapper questionMapper;
    private final IStudyService studyService;

    /**
     * 题目报错
     * design.md §3.6: POST /api/questions/report
     * 报错后题目 status 置为 2 (审核中), 抽题引擎将跳过此题
     */
    @PostMapping("/report")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult report(@Valid @RequestBody QuestionReportDTO dto) {
        Long userId = SecurityUtils.getUserId();

        QuestionReport report = new QuestionReport();
        report.setQuestionId(dto.getQuestionId());
        report.setUserId(userId);
        report.setType(dto.getType() != null ? dto.getType() : "error");
        report.setContent(dto.getContent());
        questionReportMapper.insertReport(report);

        // 熔断隔离: 单次报错即下架 (design.md §3.6: status置为2, 抽题引擎跳过, 待教务审核后重新上架)
        com.ruoyi.system.domain.Question question = questionMapper.selectQuestionById(dto.getQuestionId());
        if (question != null && question.getStatus() != 2) {
            question.setStatus(2);
            questionMapper.updateQuestion(question);
        }

        return AjaxResult.success("已提交报错，感谢反馈");
    }

    /**
     * 题库浏览器
     * design.md §2.7: GET /api/questions/list
     * 支持按 mastered | learning | new 状态筛选
     * @param status mastered / learning / new / 不传=全部
     */
    @GetMapping("/list")
    public AjaxResult list(@RequestParam(required = false) Long subjectId,
                           @RequestParam(required = false) Long courseId,
                           @RequestParam(required = false) Long chapterId,
                           @RequestParam(required = false) Integer difficulty,
                           @RequestParam(required = false) String status,
                           @RequestParam(defaultValue = "1") int page,
                           @RequestParam(defaultValue = "20") int pageSize) {
        Long userId = SecurityUtils.getUserId();
        // 前端 explorer.js 传 courseId, 后端兼容映射
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "courseId 或 subjectId 不能为空");
        }
        Map<String, Object> result = studyService.browseQuestions(userId, effectiveSubjectId, chapterId,
                difficulty, status, page, pageSize);
        return AjaxResult.success(result);
    }
}
