package com.bank.report.gateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * JWT 退出黑名单（网关侧）：退出登录后 token 摘要写入 Redis，验签后查询拦截。
 * 用 SHA-256 摘要而非 token 原文作 key：token 本身 5KB+ 且含用户声明，不入 Redis。
 * Redis 不可用时降级放行（可用性优先于吊销即时性），不因缓存故障阻断全部请求。
 */
@Slf4j
@Component
public class TokenBlacklistService {

    public static final String KEY_PREFIX = "auth:blacklist:";

    @Autowired(required = false)
    private ReactiveStringRedisTemplate redis;

    /** 查询 token 是否已被吊销；Redis 故障或异常一律返回 false（放行） */
    public Mono<Boolean> isBlacklisted(String token) {
        if (redis == null || token == null) {
            return Mono.just(false);
        }
        final String key = KEY_PREFIX + sha256(token);
        return redis.hasKey(key)
                .defaultIfEmpty(false)
                .onErrorResume(e -> {
                    log.warn("Redis黑名单查询失败，降级放行 key={} reason={}", key, e.getMessage());
                    return Mono.just(false);
                });
    }

    /** token -> SHA-256 十六进制摘要 */
    public static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
