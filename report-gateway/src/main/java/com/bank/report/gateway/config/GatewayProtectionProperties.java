package com.bank.report.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 网关边界防护配置：安全响应头 + 单 IP 限流。
 * 配置项在 Nacos report-gateway.yml 的 report.gateway.protection 下。
 */
@Component
@ConfigurationProperties(prefix = "report.gateway.protection")
public class GatewayProtectionProperties {

    /** 是否给所有响应注入安全响应头 */
    private boolean headersEnabled = true;

    /** 是否在 HTTPS 请求上输出 HSTS（HTTP 明文场景不输出，避免浏览器强制升级导致本地无法访问） */
    private boolean hstsEnabled = true;

    /** 是否开启单 IP 限流（Redis 故障时自动降级放行） */
    private boolean rateLimitEnabled = true;

    /** 普通接口每 IP 每秒请求上限 */
    private int requestsPerSecond = 100;

    /** 登录/验证码接口每 IP 每秒请求上限（叠加 sys 侧 30 次/5 分钟限流） */
    private int loginRequestsPerSecond = 10;

    /** 是否信任 X-Forwarded-For 第一段作为客户端 IP（仅在网关前有可信反向代理时开启） */
    private boolean trustForwardedFor = false;

    public boolean isHeadersEnabled() {
        return headersEnabled;
    }

    public void setHeadersEnabled(boolean headersEnabled) {
        this.headersEnabled = headersEnabled;
    }

    public boolean isHstsEnabled() {
        return hstsEnabled;
    }

    public void setHstsEnabled(boolean hstsEnabled) {
        this.hstsEnabled = hstsEnabled;
    }

    public boolean isRateLimitEnabled() {
        return rateLimitEnabled;
    }

    public void setRateLimitEnabled(boolean rateLimitEnabled) {
        this.rateLimitEnabled = rateLimitEnabled;
    }

    public int getRequestsPerSecond() {
        return requestsPerSecond;
    }

    public void setRequestsPerSecond(int requestsPerSecond) {
        this.requestsPerSecond = requestsPerSecond;
    }

    public int getLoginRequestsPerSecond() {
        return loginRequestsPerSecond;
    }

    public void setLoginRequestsPerSecond(int loginRequestsPerSecond) {
        this.loginRequestsPerSecond = loginRequestsPerSecond;
    }

    public boolean isTrustForwardedFor() {
        return trustForwardedFor;
    }

    public void setTrustForwardedFor(boolean trustForwardedFor) {
        this.trustForwardedFor = trustForwardedFor;
    }
}
