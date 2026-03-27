package com.ruoyi.system.service;

import java.util.List;
import java.util.Map;

/**
 * 仪表盘 Service
 */
public interface IDashboardService {

    Map<String, Object> overview();

    List<Map<String, Object>> subjectHeat();

    List<Map<String, Object>> alerts();
}
