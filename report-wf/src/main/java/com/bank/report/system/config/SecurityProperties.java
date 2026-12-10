package com.bank.report.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 安全策略配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "report.security")
public class SecurityProperties {

    /** JWT 签名密钥（Base64） */
    private String jwtSecret;

    /** 令牌有效期（分钟） */
    private long jwtExpireMinutes = 480;

    /** Authorization 头前缀 */
    private String tokenPrefix = "Bearer ";

    private Password password = new Password();

    @Data
    public static class Password {
        private int minLength = 8;
        private int maxLength = 32;
        private boolean complexity = true;
        private int expireDays = 90;
        private int maxRetry = 5;
        private int lockMinutes = 30;
    }
}
