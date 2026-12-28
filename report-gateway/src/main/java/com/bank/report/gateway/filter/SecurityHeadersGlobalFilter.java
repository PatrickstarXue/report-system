package com.bank.report.gateway.filter;

import com.bank.report.gateway.config.GatewayProtectionProperties;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 安全响应头过滤器（P6/E-3）。
 * 网关只输出 JSON API，因此 CSP 采用最严格的 default-src 'none'，
 * 并禁止被 iframe 嵌套（frame-ancestors 'none' + X-Frame-Options: DENY）。
 * 响应头在提交前统一写入，鉴权失败/限流/异常响应同样生效。
 */
@Component
public class SecurityHeadersGlobalFilter implements GlobalFilter, Ordered {

    private static final String CSP = "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

    private final GatewayProtectionProperties props;

    public SecurityHeadersGlobalFilter(GatewayProtectionProperties props) {
        this.props = props;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!props.isHeadersEnabled()) {
            return chain.filter(exchange);
        }
        exchange.getResponse().beforeCommit(() -> {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            headers.set("X-Content-Type-Options", "nosniff");
            headers.set("X-Frame-Options", "DENY");
            headers.set("Referrer-Policy", "no-referrer");
            headers.set("Permissions-Policy", "geolocation=(), microphone=(), camera=(), payment=()");
            headers.set("Content-Security-Policy", CSP);
            headers.set("Cross-Origin-Resource-Policy", "same-site");
            if (props.isHstsEnabled() && isHttps(exchange.getRequest())) {
                headers.set("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
            }
            return Mono.empty();
        });
        return chain.filter(exchange);
    }

    private boolean isHttps(ServerHttpRequest request) {
        if ("https".equalsIgnoreCase(request.getURI().getScheme())) {
            return true;
        }
        String proto = request.getHeaders().getFirst("X-Forwarded-Proto");
        return proto != null && "https".equalsIgnoreCase(proto.trim());
    }
}
