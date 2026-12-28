package com.bank.report.common.web.config;

import com.bank.report.common.util.JwtUtil;
import com.bank.report.common.web.filter.GatewayHeaderAuthFilter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import javax.servlet.Filter;

/**
 * 用户上下文装配的自动配置。
 *
 * 两种模式靠 report.gateway.trust-header 切换：
 *   false（默认，推荐）：从 Authorization 头解析并校验 JWT，等于在每个服务再验一次签
 *   true （仅限受信内网联调）：信任 X-User-* 请求头，不解析 JWT；可被直连伪造身份，务必显式开启
 *
 * 默认关闭信任头，保证绕过网关直连业务端口时无法用伪造的 X-User-* 头提权。
 */
@Slf4j
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class GatewayAuthAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(GatewayHeaderAuthFilter.class)
    public GatewayHeaderAuthFilter gatewayHeaderAuthFilter(
            @Value("${report.gateway.trust-header:false}") boolean trustHeader,
            ObjectProvider<JwtUtil> jwtUtilProvider,
            ObjectProvider<com.bank.report.common.api.auth.RolePermissionResolver> resolverProvider) {
        if (trustHeader) {
            log.warn("report.gateway.trust-header=true：当前服务信任 X-User-* 请求头，可被直连伪造身份，仅允许受信内网联调使用");
        }
        // resolver 是可选的：只有实现了它的服务才能在「权限头超长被网关丢弃」时按角色回查。
        // 没实现的服务在那种场景下会拿到空权限，因此每个对外提供接口的服务都应实现。
        return new GatewayHeaderAuthFilter(trustHeader,
                jwtUtilProvider.getIfAvailable(),
                resolverProvider.getIfAvailable());
    }

    @Bean
    public FilterRegistrationBean<Filter> gatewayAuthFilterRegistration(GatewayHeaderAuthFilter filter) {
        FilterRegistrationBean<Filter> reg = new FilterRegistrationBean<>(filter);
        reg.addUrlPatterns("/*");
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        reg.setAsyncSupported(true);
        return reg;
    }
}
