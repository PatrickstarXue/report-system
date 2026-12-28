package com.bank.report.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关放行规则。
 *
 * 为什么用「路径前缀白名单」而不是在配置里逐个写路由：
 * 白名单描述的是安全策略（这些接口不需要登录），和路由表（这个前缀发往哪个服务）
 * 是两件会各自变化的事，混在一起以后改一处就会误伤另一处。
 */
@Component
@ConfigurationProperties(prefix = "report.gateway")
public class GatewayAuthProperties {

    /** 无需登录即可访问的路径（Ant 风格），如 /api/auth/login */
    private List<String> whitelist = new ArrayList<>();

    /** 是否强制所有非白名单请求必须携带有效 JWT */
    private boolean authEnabled = true;

    /** 下游服务是否信任本网关透传的用户头；默认 false，仅受信内网联调时可显式置 true */
    private boolean trustHeader = false;

    public List<String> getWhitelist() {
        return whitelist;
    }

    public void setWhitelist(List<String> whitelist) {
        this.whitelist = whitelist;
    }

    public boolean isAuthEnabled() {
        return authEnabled;
    }

    public void setAuthEnabled(boolean authEnabled) {
        this.authEnabled = authEnabled;
    }

    public boolean isTrustHeader() {
        return trustHeader;
    }

    public void setTrustHeader(boolean trustHeader) {
        this.trustHeader = trustHeader;
    }
}
