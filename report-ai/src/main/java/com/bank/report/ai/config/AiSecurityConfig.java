package com.bank.report.ai.config;

import com.bank.report.common.util.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 服务安全 Bean：用于对 Authorization 中的 JWT 做二次验签。
 * 与网关及其他服务共享 report.security.jwt-secret。
 */
@Configuration
public class AiSecurityConfig {

    @Bean
    public JwtUtil jwtUtil(@Value("${report.security.jwt-secret}") String secret,
                           @Value("${report.security.jwt-expire-minutes:480}") long expireMinutes) {
        return new JwtUtil(secret, expireMinutes);
    }
}
