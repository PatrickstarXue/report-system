package com.bank.report.gateway.config;

import com.bank.report.common.util.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 网关侧只需要 JWT 的「解析」能力（验签 + 取 claims），
 * 不生成 token，因此复用 report-common 里的 JwtUtil 即可，无需重写。
 */
@Configuration
public class GatewayJwtConfig {

    @Bean
    public JwtUtil jwtUtil(@Value("${report.security.jwt-secret}") String secret,
                           @Value("${report.security.jwt-expire-minutes:480}") long expireMinutes) {
        return new JwtUtil(secret, expireMinutes);
    }
}
