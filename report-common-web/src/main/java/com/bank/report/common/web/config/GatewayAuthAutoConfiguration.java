package com.bank.report.common.web.config;

import com.bank.report.common.util.JwtUtil;
import com.bank.report.common.web.filter.GatewayHeaderAuthFilter;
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
 *   true （默认，走网关）：信 X-User-* 请求头，不解析 JWT
 *   false（本地直连调试）：从 Authorization 头解析 JWT，等价于单体行为
 *
 * 之所以做成开关而不是写死：迁移期 5 个服务要能单独启动调试，
 * 那时代理链上还没有网关，请求头是空的。
 */
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class GatewayAuthAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(GatewayHeaderAuthFilter.class)
    public GatewayHeaderAuthFilter gatewayHeaderAuthFilter(
            @Value("${report.gateway.trust-header:true}") boolean trustHeader,
            ObjectProvider<JwtUtil> jwtUtilProvider,
            ObjectProvider<com.bank.report.common.api.auth.RolePermissionResolver> resolverProvider) {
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
