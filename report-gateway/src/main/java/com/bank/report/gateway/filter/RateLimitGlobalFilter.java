package com.bank.report.gateway.filter;

import com.bank.report.gateway.config.GatewayProtectionProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 网关单 IP 固定窗口限流（P6/E-4）。
 *
 * 设计：
 * - 先于鉴权执行，未登录的洪泛请求在网关层即被拦截，不消耗 JWT 验签与下游资源；
 * - 登录/验证码接口用更低的阈值（与 sys 侧 30 次/5 分钟账号/IP 限流互补）；
 * - Redis 计数（INCR + PEXPIRE 原子 Lua），多实例共享额度；
 * - Redis 故障或超时（300ms）时降级放行并冷却 30 秒，可用性优先。
 */
@Slf4j
@Component
public class RateLimitGlobalFilter implements GlobalFilter, Ordered {

    private static final DefaultRedisScript<Long> INCR_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]); "
                    + "if c == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end; "
                    + "return c;", Long.class);

    private static final String KEY_API = "report:rl:api:";
    private static final String KEY_LOGIN = "report:rl:login:";
    private static final long WINDOW_MS = 2000L;
    private static final long REDIS_TIMEOUT_MS = 300L;
    private static final long FAIL_COOLDOWN_MS = 30_000L;

    private final GatewayProtectionProperties props;

    @Autowired(required = false)
    private ReactiveStringRedisTemplate redis;

    private final AtomicLong bypassUntil = new AtomicLong(0L);
    private final AtomicBoolean degradedLogged = new AtomicBoolean(false);

    public RateLimitGlobalFilter(GatewayProtectionProperties props) {
        this.props = props;
    }

    @Override
    public int getOrder() {
        return -110;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!props.isRateLimitEnabled() || redis == null) {
            return chain.filter(exchange);
        }
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        boolean login = path.startsWith("/api/auth/login") || path.startsWith("/api/auth/captcha");
        int limit = login ? props.getLoginRequestsPerSecond() : props.getRequestsPerSecond();
        if (limit <= 0) {
            return chain.filter(exchange);
        }
        if (System.currentTimeMillis() < bypassUntil.get()) {
            return chain.filter(exchange);
        }
        long second = System.currentTimeMillis() / 1000L;
        String key = (login ? KEY_LOGIN : KEY_API) + clientIp(request) + ":" + second;
        return redis.execute(INCR_SCRIPT, Collections.singletonList(key), Collections.<Object>singletonList(String.valueOf(WINDOW_MS)))
                .next()
                .timeout(Duration.ofMillis(REDIS_TIMEOUT_MS))
                .map(count -> count == null || count <= limit)
                .defaultIfEmpty(true)
                .onErrorResume(e -> {
                    bypassUntil.set(System.currentTimeMillis() + FAIL_COOLDOWN_MS);
                    if (degradedLogged.compareAndSet(false, true)) {
                        log.warn("Redis限流不可用，降级放行 {} 秒 reason={}", FAIL_COOLDOWN_MS / 1000, e.getMessage());
                    }
                    return Mono.just(true);
                })
                .doOnNext(allowed -> {
                    bypassUntil.set(0L);
                    if (degradedLogged.compareAndSet(true, false)) {
                        log.info("Redis限流已恢复");
                    }
                })
                .flatMap(allowed -> Boolean.TRUE.equals(allowed)
                        ? chain.filter(exchange)
                        : reject(exchange));
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        exchange.getResponse().getHeaders().set("Retry-After", "1");
        String body = "{\"code\":429,\"success\":false,\"message\":\"请求过于频繁，请稍后重试\",\"data\":null}";
        DataBuffer buffer = exchange.getResponse().bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private String clientIp(ServerHttpRequest request) {
        if (props.isTrustForwardedFor()) {
            String xff = request.getHeaders().getFirst("X-Forwarded-For");
            if (xff != null && !xff.trim().isEmpty()) {
                int comma = xff.indexOf(',');
                String first = (comma > 0 ? xff.substring(0, comma) : xff).trim();
                if (!first.isEmpty()) {
                    return first;
                }
            }
        }
        InetSocketAddress remote = request.getRemoteAddress();
        if (remote == null || remote.getAddress() == null) {
            return "unknown";
        }
        return remote.getAddress().getHostAddress();
    }
}
