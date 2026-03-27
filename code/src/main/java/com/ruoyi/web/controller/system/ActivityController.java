package com.ruoyi.web.controller.system;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.domain.Activity;
import com.ruoyi.system.service.IActivityService;
import javax.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/system/activity")
public class ActivityController {
    private final IActivityService activityService;

    public ActivityController(IActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('iiqe:activity:list')")
    public AjaxResult list(@RequestParam(required = false) String type,
                           @RequestParam(required = false) String status) {
        return AjaxResult.success(activityService.listActivities(type, status));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('iiqe:activity:add')")
    public AjaxResult save(@Valid @RequestBody Activity activity) {
        activityService.saveActivity(activity);
        return AjaxResult.success();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('iiqe:activity:edit')")
    public AjaxResult update(@PathVariable Long id, @Valid @RequestBody Activity activity) {
        activity.setId(id);
        activityService.updateActivity(activity);
        return AjaxResult.success();
    }

    @GetMapping("/stats")
    @PreAuthorize("@ss.hasPermi('iiqe:activity:stats')")
    public AjaxResult stats() {
        return AjaxResult.success(activityService.activityStats());
    }

    @GetMapping("/logs")
    @PreAuthorize("@ss.hasPermi('iiqe:activity:logs')")
    public AjaxResult logs(@RequestParam(required = false) Long activityId) {
        return AjaxResult.success(activityService.activityLogs(activityId));
    }

    @GetMapping("/logs/export")
    @PreAuthorize("@ss.hasPermi('iiqe:activity:logs:export')")
    public ResponseEntity<String> logsExport(@RequestParam(required = false) Long activityId) {
        String csv = activityService.exportActivityLogsCsv(activityId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=activity-logs.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }

    @PostMapping("/{id}/coupon/distribute")
    @PreAuthorize("@ss.hasPermi('iiqe:activity:coupon:distribute')")
    public AjaxResult distribute(@PathVariable Long id, @RequestParam(defaultValue = "1") Integer count) {
        return AjaxResult.success(activityService.distributeCoupon(id, count));
    }
}
