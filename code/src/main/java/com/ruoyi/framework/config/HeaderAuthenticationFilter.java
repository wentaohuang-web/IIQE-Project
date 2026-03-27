package com.ruoyi.framework.config;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 基于 Header 的认证过滤器
 * B-P0-4 修复: 增加 HMAC-SHA256 签名验证, 防止伪造 X-User-Id
 *
 * 网关/BFF 层用共享密钥对 "userId:timestamp" 做 HMAC 签名,
 * 本 Filter 校验签名合法性后才信任 X-User-Id.
 *
 * Header 协议:
 *   X-User-Id: 用户ID
 *   X-Permissions: 逗号分隔的权限列表
 *   X-Timestamp: Unix 毫秒时间戳 (防重放, 容差 5 分钟)
 *   X-Signature: HMAC-SHA256(secret, "userId:timestamp") 的 hex 编码
 *
 * 生产环境应进一步替换为 JWT Token 验证; 本实现为 V1 增强方案.
 */
public class HeaderAuthenticationFilter extends OncePerRequestFilter {

    private static final String HEADER_USER_ID = "X-User-Id";
    private static final String HEADER_PERMISSIONS = "X-Permissions";
    private static final String HEADER_TIMESTAMP = "X-Timestamp";
    private static final String HEADER_SIGNATURE = "X-Signature";

    /** 签名容差: 5 分钟防重放 */
    private static final long TIMESTAMP_TOLERANCE_MS = 5 * 60 * 1000L;

    private final String hmacSecret;

    public HeaderAuthenticationFilter(String hmacSecret) {
        this.hmacSecret = StringUtils.hasText(hmacSecret)
                ? hmacSecret
                : "iiqe_v1_default_hmac_secret_change_me";
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String userId = request.getHeader(HEADER_USER_ID);
        if (StringUtils.hasText(userId)) {
            // B-P0-4: 验证 HMAC 签名, 拒绝伪造请求
            String timestamp = request.getHeader(HEADER_TIMESTAMP);
            String signature = request.getHeader(HEADER_SIGNATURE);

            if (!verifySignature(userId.trim(), timestamp, signature)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":401,\"msg\":\"签名验证失败\"}");
                return;
            }

            String permsHeader = request.getHeader(HEADER_PERMISSIONS);
            List<SimpleGrantedAuthority> authorities;
            if (StringUtils.hasText(permsHeader)) {
                authorities = Arrays.stream(permsHeader.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(SimpleGrantedAuthority::new)
                        .collect(Collectors.toList());
            } else {
                authorities = Collections.emptyList();
            }

            UsernamePasswordAuthenticationToken auth =
                    new UsernamePasswordAuthenticationToken(userId.trim(), null, authorities);
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 验证 HMAC-SHA256 签名
     * @return true 如果签名有效且时间戳在容差范围内
     */
    private boolean verifySignature(String userId, String timestamp, String signature) {
        if (!StringUtils.hasText(timestamp) || !StringUtils.hasText(signature)) {
            return false;
        }
        // 防重放: 校验时间戳
        try {
            long ts = Long.parseLong(timestamp);
            long now = System.currentTimeMillis();
            if (Math.abs(now - ts) > TIMESTAMP_TOLERANCE_MS) {
                return false;
            }
        } catch (NumberFormatException e) {
            return false;
        }
        // HMAC-SHA256 校验
        try {
            String payload = userId + ":" + timestamp;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String expected = toHex(hash);
            return expected.equalsIgnoreCase(signature);
        } catch (Exception e) {
            return false;
        }
    }

    private String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
