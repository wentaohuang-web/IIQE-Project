package com.ruoyi.framework.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security 配置
 * P0 修复: 对 /system/** (B端管理接口) 要求 Token 认证,
 *          C端 /api/** 允许匿名但业务层通过 SecurityUtils 获取 userId
 */
@Configuration
@EnableGlobalMethodSecurity(prePostEnabled = true)
public class SecurityConfig {
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Value("${auth.hmac-secret:iiqe_v1_default_hmac_secret_change_me}") String hmacSecret
    ) throws Exception {
        http
                .csrf().disable()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS).and()
                .authorizeRequests()
                        .antMatchers("/h2-console/**", "/actuator/**", "/error").permitAll()
                        .antMatchers("/system/**").authenticated()
                        .anyRequest().permitAll().and()
                // 简易 Token 认证: 基于 X-User-Id header 的 pre-auth filter
                .addFilterBefore(new HeaderAuthenticationFilter(hmacSecret),
                        org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
                .httpBasic().disable()
                .formLogin().disable()
                .logout()
                // 允许 H2 控制台 iframe
                .and()
                .headers().frameOptions().sameOrigin();
        return http.build();
    }
}
