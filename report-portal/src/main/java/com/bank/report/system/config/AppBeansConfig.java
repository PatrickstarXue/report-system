package com.bank.report.system.config;

import com.bank.report.common.util.CryptoUtil;
import com.bank.report.common.util.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 基础工具 Bean
 */
@Configuration
public class AppBeansConfig {

    @Bean
    public JwtUtil jwtUtil(SecurityProperties properties) {
        return new JwtUtil(properties.getJwtSecret(), properties.getJwtExpireMinutes());
    }

    @Bean
    public CryptoUtil cryptoUtil(@Value("${report.crypto.sm4-key}") String sm4Key,
                                 @Value("${report.crypto.sm4-legacy-keys:}") String legacyKeys) {
        return new CryptoUtil(sm4Key, legacyKeys);
    }
}
