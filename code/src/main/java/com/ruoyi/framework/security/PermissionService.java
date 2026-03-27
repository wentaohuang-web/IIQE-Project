package com.ruoyi.framework.security;

import javax.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 权限判定服务 (SpEL: @ss.hasPermi)
 * P0 修复: 无 X-Permissions 时默认拒绝, 而非默认放行
 */
@Component("ss")
public class PermissionService {
    public boolean hasPermi(String perm) {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return false; // 无请求上下文 → 拒绝
        }
        HttpServletRequest request = attrs.getRequest();
        String permsHeader = request.getHeader("X-Permissions");
        if (!StringUtils.hasText(permsHeader)) {
            return false; // 无权限头 → 拒绝 (P0: 修复原来的默认放行)
        }
        Set<String> perms = new HashSet<>(Arrays.asList(permsHeader.split(",")));
        return perms.contains("*:*:*") || perms.contains("*") || perms.contains(perm);
    }
}
