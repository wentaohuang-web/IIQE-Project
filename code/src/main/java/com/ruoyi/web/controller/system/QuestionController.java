package com.ruoyi.web.controller.system;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.mapper.QuestionReportMapper;
import com.ruoyi.system.service.IQuestionService;
import javax.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/system/question")
public class QuestionController {
    private final IQuestionService questionService;
    private final QuestionReportMapper questionReportMapper;

    public QuestionController(IQuestionService questionService, QuestionReportMapper questionReportMapper) {
        this.questionService = questionService;
        this.questionReportMapper = questionReportMapper;
    }

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('iiqe:question:list')")
    public AjaxResult list(@RequestParam(required = false) Long subjectId,
                           @RequestParam(required = false) Integer difficulty,
                           @RequestParam(required = false) Integer status,
                           @RequestParam(required = false) String keyword) {
        return AjaxResult.success(questionService.listQuestions(subjectId, difficulty, status, keyword));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:question:query')")
    public AjaxResult getDetail(@PathVariable Long id) {
        return AjaxResult.success(questionService.getQuestionById(id));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('iiqe:question:add')")
    public AjaxResult save(@Valid @RequestBody Question question) {
        questionService.saveQuestion(question);
        return AjaxResult.success();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:question:edit')")
    public AjaxResult update(@PathVariable Long id, @Valid @RequestBody Question question) {
        question.setId(id);
        questionService.updateQuestion(question);
        return AjaxResult.success();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:question:remove')")
    public AjaxResult delete(@PathVariable Long id) {
        questionService.deleteQuestion(id);
        return AjaxResult.success();
    }

    @PostMapping("/recalculate-difficulty")
    @PreAuthorize("@ss.hasPermi('iiqe:question:recalculate')")
    public AjaxResult recalculate() {
        return AjaxResult.success(questionService.recalculateDifficulty());
    }

    @PostMapping("/importData")
    @PreAuthorize("@ss.hasPermi('iiqe:question:import')")
    public AjaxResult importData(@RequestParam("file") MultipartFile file,
                                 @RequestParam("courseId") Long courseId,
                                 @RequestParam("subjectId") Long subjectId,
                                 @RequestParam(value = "defaultChapterId", required = false) Long defaultChapterId,
                                 @RequestParam(value = "conflictPolicy", defaultValue = "skip") String conflictPolicy) {
        String result = questionService.importQuestions(file, courseId, subjectId, defaultChapterId, conflictPolicy);
        return AjaxResult.success(result);
    }

    @GetMapping("/export")
    @PreAuthorize("@ss.hasPermi('iiqe:question:export')")
    public ResponseEntity<String> export(@RequestParam(required = false) Long subjectId,
                                         @RequestParam(required = false) Integer difficulty,
                                         @RequestParam(required = false) Integer status,
                                         @RequestParam(required = false) String keyword) {
        String csv = questionService.exportQuestionsCsv(subjectId, difficulty, status, keyword);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=questions.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }

    @GetMapping("/import/template")
    @PreAuthorize("@ss.hasPermi('iiqe:question:template')")
    public ResponseEntity<String> importTemplate() {
        String csv = "题目,选项,正确答案,解析,难度,是否押题,章节ID,参考章节\n" +
                "样例题,\"[{\"\"label\"\":\"\"A\"\",\"\"content\"\":\"\"选项A\"\"},{\"\"label\"\":\"\"B\"\",\"\"content\"\":\"\"选项B\"\"}]\",A,示例解析,1,0,1,第一章\n";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=question-import-template.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }

    // ======== 题目报错管理 (B端审核) ========

    @GetMapping("/reports")
    @PreAuthorize("@ss.hasPermi('iiqe:question:report:list')")
    public AjaxResult reportList(@RequestParam(required = false) String status,
                                  @RequestParam(required = false) Long questionId) {
        return AjaxResult.success(questionReportMapper.selectReportList(status, questionId));
    }

    @PostMapping("/reports/{id}/resolve")
    @PreAuthorize("@ss.hasPermi('iiqe:question:report:resolve')")
    public AjaxResult resolveReport(@PathVariable Long id,
                                     @RequestParam String status,
                                     @RequestParam(required = false) String resolveRemark) {
        questionReportMapper.updateReportStatus(id, status, resolveRemark);
        return AjaxResult.success("处理成功");
    }
}
