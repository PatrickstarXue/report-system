package com.bank.report.common.util;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * JWT 令牌工具
 * 生产环境应替换为国密 SM2 签名实现（架构说明书 9.2 会话安全）
 */
public class JwtUtil {

    private final byte[] key;
    private final long expireMillis;

    public JwtUtil(String secret, long expireMinutes) {
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException e) {
            decoded = secret.getBytes(StandardCharsets.UTF_8);
        }
        if (decoded.length < 32) {
            throw new IllegalArgumentException("JWT 密钥长度不足 32 字节");
        }
        this.key = decoded;
        this.expireMillis = expireMinutes * 60L * 1000L;
    }

    public String generateToken(LoginUser user) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getUserId());
        claims.put("username", user.getUsername());
        claims.put("realName", user.getRealName());
        claims.put("orgId", user.getOrgId());
        claims.put("orgCode", user.getOrgCode());
        claims.put("orgPath", user.getOrgPath());
        claims.put("dataScope", user.getDataScope());
        claims.put("roles", join(user.getRoles()));
        claims.put("permissions", join(user.getPermissions()));

        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(user.getUserId())
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + expireMillis))
                .signWith(Keys.hmacShaKeyFor(key), SignatureAlgorithm.HS256)
                .compact();
    }

    /**
     * 解析令牌，失败时抛出统一业务异常
     */
    public LoginUser parse(String token) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(Keys.hmacShaKeyFor(key))
                    .build()
                    .parseClaimsJws(token)
                    .getBody();

            LoginUser user = new LoginUser();
            user.setUserId(getString(claims, "userId"));
            user.setUsername(getString(claims, "username"));
            user.setRealName(getString(claims, "realName"));
            user.setOrgId(getString(claims, "orgId"));
            user.setOrgCode(getString(claims, "orgCode"));
            user.setOrgPath(getString(claims, "orgPath"));
            user.setDataScope(getString(claims, "dataScope"));
            user.setRoles(split(claims.get("roles", String.class)));
            user.setPermissions(split(claims.get("permissions", String.class)));
            user.setLoginTime(claims.getIssuedAt() == null ? null : claims.getIssuedAt().getTime());
            return user;
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ResultCode.TOKEN_EXPIRED);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
    }

    private String getString(Claims claims, String key) {
        Object value = claims.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private String join(Set<String> set) {
        return set == null || set.isEmpty() ? "" : String.join(",", set);
    }

    private Set<String> split(String value) {
        if (value == null || value.isEmpty()) {
            return new HashSet<>();
        }
        return new HashSet<>(Arrays.asList(value.split(",")));
    }
}
