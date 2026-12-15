package com.bank.report.sys.security;

import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.util.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

/** JWT 签发/验签守卫用例（唯一安全边界：过期、篡改、短密钥） */
class JwtUtilTest {

    // 含 '!' 确保不是合法 Base64，走 UTF-8 回退；长度 > 32 字节
    private static final String SECRET = "JwtTestSecret-2026!report-system-key";

    private static JwtUtil util(long expireMinutes) {
        return new JwtUtil(SECRET, expireMinutes);
    }

    private static LoginUser user() {
        LoginUser u = new LoginUser();
        u.setUserId("U001");
        u.setUsername("admin");
        u.setRealName("管理员");
        u.setOrgId("O001");
        u.setOrgCode("ROOT");
        u.setOrgPath("/O001/");
        u.setDataScope("ALL");
        u.setRoles(new HashSet<>(Arrays.asList("ADMIN", "REPORTER")));
        u.setPermissions(new HashSet<>(Arrays.asList("func:system:user", "func:report:generate")));
        return u;
    }

    @Test
    @DisplayName("签发后解析：核心声明无损往返")
    void roundTrip() {
        String token = util(480).generateToken(user());
        LoginUser parsed = util(480).parse(token);
        assertEquals("U001", parsed.getUserId());
        assertEquals("admin", parsed.getUsername());
        assertEquals("管理员", parsed.getRealName());
        assertEquals("O001", parsed.getOrgId());
        assertEquals("ROOT", parsed.getOrgCode());
        assertEquals("/O001/", parsed.getOrgPath());
        assertEquals("ALL", parsed.getDataScope());
        assertTrue(parsed.getRoles().contains("ADMIN"));
        assertTrue(parsed.getRoles().contains("REPORTER"));
        assertTrue(parsed.getPermissions().contains("func:system:user"));
        assertNotNull(parsed.getLoginTime());
    }

    @Test
    @DisplayName("过期令牌抛出 TOKEN_EXPIRED")
    void expiredToken() {
        String token = util(-1).generateToken(user());
        BusinessException ex = assertThrows(BusinessException.class, () -> util(480).parse(token));
        assertEquals(1006, ex.getCode());
    }

    @Test
    @DisplayName("篡改令牌抛出 UNAUTHORIZED")
    void tamperedToken() {
        String token = util(480).generateToken(user());
        String tampered = token.substring(0, token.length() - 2)
                + (token.endsWith("a") ? "bb" : "aa");
        BusinessException ex = assertThrows(BusinessException.class, () -> util(480).parse(tampered));
        assertEquals(401, ex.getCode());
    }

    @Test
    @DisplayName("密钥长度不足 32 字节直接拒绝构造")
    void shortSecretRejected() {
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("short", 480));
    }

    @Test
    @DisplayName("错误密钥验签失败")
    void wrongSecretRejected() {
        String token = util(480).generateToken(user());
        JwtUtil another = new JwtUtil("WrongSecret-2026!report-system-key", 480);
        assertThrows(BusinessException.class, () -> another.parse(token));
    }
}
