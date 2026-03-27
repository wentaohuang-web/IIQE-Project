package com.ruoyi.web.controller.system;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.service.IDashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/system/dashboard")
public class DashboardController {
    private final IDashboardService dashboardService;

    public DashboardController(IDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/overview")
    @PreAuthorize("@ss.hasPermi('iiqe:dashboard:overview')")
    public AjaxResult overview() {
        return AjaxResult.success(dashboardService.overview());
    }

    @GetMapping("/subject-heat")
    @PreAuthorize("@ss.hasPermi('iiqe:dashboard:subjectHeat')")
    public AjaxResult subjectHeat() {
        return AjaxResult.success(dashboardService.subjectHeat());
    }

    @GetMapping("/alerts")
    @PreAuthorize("@ss.hasPermi('iiqe:dashboard:alerts')")
    public AjaxResult alerts() {
        return AjaxResult.success(dashboardService.alerts());
    }
}
