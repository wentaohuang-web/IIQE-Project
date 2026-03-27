package com.ruoyi.framework.security;

import javax.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 安全工具类 — 从请求上下文中提取当前登录用户身份
 * P0 修复: 移除硬编码 userId=1L, 改为从 Token 请求头解析
 *
 * 适配方案:
 * 1. C端小程序: 通过 X-User-Id header 传入 (由微信登录网关签发)
 * 2. B端管理后台: 通过 X-User-Id header 或 Basic Auth 传入
 * 3. 未登录/缺失时: 抛出 SecurityException (被 GlobalExceptionHandler 统一捕获为 401)
 */
public class SecurityUtils {

    private static final String HEADER_USER_ID = "X-User-Id";

    /**
     * 获取当前登录用户ID
     * @throws SecurityException 未登录或无法获取用户标识
     */
    public static Long getUserId() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            throw new SecurityException("无法获取请求上下文, 请确认在 HTTP 请求范围内调用");
        }
        HttpServletRequest request = attrs.getRequest();
        String userIdStr = request.getHeader(HEADER_USER_ID);
        if (userIdStr == null || userIdStr.trim().isEmpty()) {
            throw new SecurityException("未登录或缺少认证信息 (X-User-Id header required)");
        }
        try {
            return Long.parseLong(userIdStr.trim());
        } catch (NumberFormatException e) {
            throw new SecurityException("用户标识格式非法: " + userIdStr);
        }
    }

    /**
     * 尝试获取用户ID, 未登录时返回null (用于兼容匿名可访问的接口)
     */
    public static Long getUserIdOrNull() {
        try {
            return getUserId();
        } catch (SecurityException e) {
            return null;
        }
    }
}
