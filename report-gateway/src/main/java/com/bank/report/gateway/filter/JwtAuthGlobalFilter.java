package com.bank.report.gateway.filter;

import com.bank.report.common.security.LoginUser;
import com.bank.report.common.util.JwtUtil;
import com.bank.report.common.util.PermissionCodec;
import com.bank.report.gateway.config.GatewayAuthProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 全局鉴权过滤器：验签 + 用户上下文透传 + 防伪造。
 *
 * 三个关键点：
 * 1) 必须先「剥掉」客户端自带的 X-User-* 头，再写入服务端解析结果。
 *    否则任何人只要伪造一个 X-User-Id 就能冒充超管——这是网关最容易被踩的坑。
 * 2) 中文姓名放请求头必须编码。HTTP header 只允许 ISO-8859-1，
 *    直接塞 UTF-8 中文会被 Tomcat 丢弃或乱码，这里用 URLEncoder 编码，
 *    下游 GatewayHeaderAuthFilter 用 URLDecoder 还原。
 * 3) 校验失败立刻返回 JSON，不要放行到下游再由下游报 401，
 *    否则未登录请求会打到业务库，白白消耗连接。
 */
@Slf4j
@Component
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    /** 下游服务约定读取的用户头 */
    public static final String H_USER_ID = "X-User-Id";
    public static final String H_USER_NAME = "X-User-Name";
    public static final String H_REAL_NAME = "X-Real-Name";
    public static final String H_ORG_ID = "X-Org-Id";
    public static final String H_ORG_CODE = "X-Org-Code";
    public static final String H_ROLES = "X-Roles";
    public static final String H_PERMS = "X-Perms";

    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final String BEARER = "Bearer ";

    /**
     * 权限头长度上限。
     *
     * 上限由 Tomcat 的 maxHttpHeaderSize（默认 8192 字节）决定，且它针对的是
     * 「整个请求头块」而不是单个头。实测：admin 的 JWT 本身就有 5881 字符，
     * 再加 4000 字符的权限头必然 400；加 2000 字符则正常。
     *
     * 所以这里只给 1024 字符——留给 token、Cookie、UA、Referer 等足够余量。
     * 超过就干脆不发，让下游按角色加载，宁可多一次查库也不要请求失败。
     */
    private static final int MAX_PERMS_HEADER = 1024;

    private final GatewayAuthProperties props;
    private final JwtUtil jwtUtil;
    private final TokenBlacklistService tokenBlacklistService;

    public JwtAuthGlobalFilter(GatewayAuthProperties props, JwtUtil jwtUtil,
                               TokenBlacklistService tokenBlacklistService) {
        this.props = props;
        this.jwtUtil = jwtUtil;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @Override
    public int getOrder() {
        // 早于 Gateway 的 RouteToRequestUrlFilter（10000），保证转发前已替换请求头
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // 预检请求直接放过，浏览器不带 token
        if (org.springframework.http.HttpMethod.OPTIONS.equals(request.getMethod())) {
            return chain.filter(exchange);
        }

        // 无论如何先剥掉客户端可能伪造的身份头
        ServerHttpRequest.Builder builder = request.mutate()
                .headers(h -> {
                    h.remove(H_USER_ID);
                    h.remove(H_USER_NAME);
                    h.remove(H_REAL_NAME);
                    h.remove(H_ORG_ID);
                    h.remove(H_ORG_CODE);
                    h.remove(H_ROLES);
                    h.remove(H_PERMS);
                });

        if (!props.isAuthEnabled() || isWhitelisted(path)) {
            return chain.filter(exchange.mutate().request(builder.build()).build());
        }

        String token = resolveToken(request.getHeaders());
        if (!StringUtils.hasText(token)) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, 401, "未登录或登录已过期");
        }

        LoginUser user;
        try {
            user = jwtUtil.parse(token);
        } catch (Exception e) {
            log.debug("网关验签失败 path={} reason={}", path, e.getMessage());
            return reject(exchange, HttpStatus.UNAUTHORIZED, 401, "登录凭证无效或已过期");
        }
        if (user == null || !StringUtils.hasText(user.getUserId())) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, 401, "登录凭证无效");
        }

        // 退出吊销：验签通过后查 Redis 黑名单（token 摘要），命中即拒绝。
        // 查询在 Redis 故障时降级放行，不阻断正常请求。
        return tokenBlacklistService.isBlacklisted(token).flatMap(blacklisted -> {
            if (Boolean.TRUE.equals(blacklisted)) {
                log.debug("网关拦截已退出token path={} user={}", path, user.getUsername());
                return reject(exchange, HttpStatus.UNAUTHORIZED, 401, "登录已失效，请重新登录");
            }
            return forward(exchange, chain, builder, user);
        });
    }

    /** 写入用户上下文头并放行（从原 filter 末尾抽出的逻辑，供黑名单判断回调复用） */
    private Mono<Void> forward(ServerWebExchange exchange, GatewayFilterChain chain,
                               ServerHttpRequest.Builder builder, LoginUser user) {
        builder.header(H_USER_ID, user.getUserId())
                .header(H_USER_NAME, safe(user.getUsername()))
                .header(H_REAL_NAME, encode(user.getRealName()))
                .header(H_ORG_ID, safe(user.getOrgId()))
                .header(H_ORG_CODE, safe(user.getOrgCode()))
                .header(H_ROLES, join(user.getRoles()));

        // 权限码不能裸拼：超管 130+ 条、4000+ 字符，叠加 5.8KB 的 token 后
        // 整个请求头块会超过 Tomcat 的 8KB 上限，下游直接回 400 Bad Request，
        // 且报错在容器层、业务日志里看不到。压缩只能省 15%，救不了。
        // 因此：能放下就发（小角色用户省一次查库），放不下就不发，
        // 下游 GatewayHeaderAuthFilter 会按 X-Roles 自行加载权限。
        String perms = PermissionCodec.encode(user.getPermissions());
        if (perms.length() <= MAX_PERMS_HEADER) {
            builder.header(H_PERMS, perms);
        } else {
            log.debug("权限头过长({} 字符, {} 条)，本次不透传，由下游按角色加载 user={}",
                    perms.length(),
                    user.getPermissions() == null ? 0 : user.getPermissions().size(),
                    user.getUsername());
        }

        return chain.filter(exchange.mutate().request(builder.build()).build());
    }

    private boolean isWhitelisted(String path) {
        for (String pattern : props.getWhitelist()) {
            if (MATCHER.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private String resolveToken(HttpHeaders headers) {
        String auth = headers.getFirst(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(auth)) {
            return auth.startsWith(BEARER) ? auth.substring(BEARER.length()) : auth;
        }
        // 兼容前端无法自定义头的老场景（如直接打开文件下载链接）
        String queryToken = headers.getFirst("X-Access-Token");
        return StringUtils.hasText(queryToken) ? queryToken : null;
    }

    private String safe(String v) {
        return v == null ? "" : v;
    }

    private String encode(String v) {
        if (!StringUtils.hasText(v)) {
            return "";
        }
        try {
            return URLEncoder.encode(v, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return v;
        }
    }

    private String join(Set<String> set) {
        return set == null || set.isEmpty() ? "" : String.join(",", set);
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, int code, String msg) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":" + code + ",\"success\":false,\"message\":\"" + msg + "\",\"data\":null}";
        DataBuffer buffer = exchange.getResponse().bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
