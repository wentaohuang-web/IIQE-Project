package com.ruoyi.web.controller.system;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.service.IAppUserService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/system/user")
public class UserController {
    private final IAppUserService appUserService;

    public UserController(IAppUserService appUserService) {
        this.appUserService = appUserService;
    }

    @GetMapping("/register/list")
    @PreAuthorize("@ss.hasPermi('iiqe:user:register:list')")
    public AjaxResult registerList(@RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) String memberType) {
        return AjaxResult.success(appUserService.listRegisterUsers(keyword, memberType));
    }

    @GetMapping("/register/export")
    @PreAuthorize("@ss.hasPermi('iiqe:user:register:export')")
    public ResponseEntity<String> registerExport(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String memberType) {
        String csv = appUserService.exportRegisterUsersCsv(keyword, memberType);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=register-users.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }

    @PostMapping("/{id}/renew")
    @PreAuthorize("@ss.hasPermi('iiqe:user:renew')")
    public AjaxResult renew(@PathVariable Long id, @RequestParam String expireAt) {
        appUserService.renewUser(id, expireAt);
        return AjaxResult.success();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:user:remove')")
    public AjaxResult delete(@PathVariable Long id) {
        appUserService.deleteUser(id);
        return AjaxResult.success();
    }

    @GetMapping("/learning/list")
    @PreAuthorize("@ss.hasPermi('iiqe:user:learning:list')")
    public AjaxResult learningList(@RequestParam(required = false) Long subjectId,
                                   @RequestParam(required = false) String predictedStatus) {
        return AjaxResult.success(appUserService.listLearningUsers(subjectId, predictedStatus));
    }

    @GetMapping("/learning/export")
    @PreAuthorize("@ss.hasPermi('iiqe:user:learning:export')")
    public ResponseEntity<String> learningExport(@RequestParam(required = false) Long subjectId,
                                                 @RequestParam(required = false) String predictedStatus) {
        String csv = appUserService.exportLearningUsersCsv(subjectId, predictedStatus);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=learning-users.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }

    @GetMapping("/{id}/learning-report")
    @PreAuthorize("@ss.hasPermi('iiqe:user:learning:report')")
    public AjaxResult report(@PathVariable Long id) {
        return AjaxResult.success(appUserService.learningReport(id));
    }

    @PostMapping("/{id}/learning/reset")
    @PreAuthorize("@ss.hasPermi('iiqe:user:learning:reset')")
    public AjaxResult reset(@PathVariable Long id) {
        appUserService.resetLearning(id);
        return AjaxResult.success();
    }
}
