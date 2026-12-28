package com.bank.report.sys.config;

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

    /** 登录验证码开关 */
    private boolean captchaEnabled = true;

    /** 验证码有效期（秒） */
    private int captchaExpireSeconds = 120;

    /** IP 维度登录限流：窗口内最大尝试次数 */
    private int loginIpLimit = 30;

    /** IP 维度限流窗口（秒） */
    private int loginIpWindowSeconds = 300;

    /** 账号维度登录限流：窗口内最大尝试次数 */
    private int loginUserLimit = 10;

    /** 账号维度限流窗口（秒） */
    private int loginUserWindowSeconds = 300;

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
