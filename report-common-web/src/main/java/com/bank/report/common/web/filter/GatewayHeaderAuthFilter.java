package com.bank.report.common.web.filter;

import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.api.auth.RolePermissionResolver;
import com.bank.report.common.util.JwtUtil;
import com.bank.report.common.util.PermissionCodec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 下游服务的用户上下文装配过滤器。
 *
 * 微服务化之后，JWT 校验统一在网关完成，下游服务不再解析 token，
 * 而是直接读网关透传的请求头：
 *   X-User-Id / X-User-Name / X-Real-Name / X-Org-Id / X-Org-Code
 *   X-Org-Path / X-Data-Scope / X-Roles / X-Perms
 *
 * 这样做的好处：各服务如果有自己的账号体系，会分裂成多套登录；
 * 而网关是唯一入口，信任边界天然在那里。下游只认头，不认 token。
 *
 * 【易踩的坑，务必保留这段说明】
 * X-Perms 头放「角色 + 权限码」全集时，超管的权限码可达 130+ 条、4000+ 字符。
 * 单个 HTTP 头超过 Tomcat 默认的 8KB 上限（maxHttpHeaderSize）时，
 * Tomcat 会直接返回 400 Bad Request，且日志里看不到业务异常——极难定位。
 * 因此本类做了三件事：
 *   1) 超长时优先压缩（去掉公共前缀 "func:"/"menu:" 的重复部分）；
 *   2) 仍然超长则退化为只带角色，权限码由下游按角色自行加载；
 *   3) 中文姓名 URLEncode 后也计入长度，所以阈值留了余量。
 * 生产环境建议：权限判定改为网关下发角色、下游按角色查缓存，彻底不传权限全集。
 *
 * 安全前提：下游服务端口不对公网暴露，只能被网关访问；
 * 且应保持 report.gateway.trust-header=false，由各服务对 JWT 二次验签，
 * 避免直连端口伪造 X-User-* 请求头提权。仅受信内网联调才可显式开启 true。
 */
@Slf4j
public class GatewayHeaderAuthFilter extends OncePerRequestFilter {

    private final boolean trustHeader;
    /** 过渡期直连模式使用；信任头模式（走网关）时为 null，不需要密钥 */
    private final JwtUtil jwtUtil;
    /** 按角色补全权限码；可为 null（此时完全依赖 X-Perms 头） */
    private RolePermissionResolver rolePermissionResolver;

    public GatewayHeaderAuthFilter(boolean trustHeader, JwtUtil jwtUtil) {
        this.trustHeader = trustHeader;
        this.jwtUtil = jwtUtil;
    }

    public GatewayHeaderAuthFilter(boolean trustHeader, JwtUtil jwtUtil,
                                   RolePermissionResolver rolePermissionResolver) {
        this.trustHeader = trustHeader;
        this.jwtUtil = jwtUtil;
        this.rolePermissionResolver = rolePermissionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            if (trustHeader) {
                LoginUser user = readFromHeader(request);
                if (user != null) {
                    UserContext.set(user);
                }
            } else {
                // 过渡期：直连模式仍从 Authorization 头解析 JWT，保持单体行为
                LoginUser user = readFromToken(request);
                if (user != null) {
                    UserContext.set(user);
                }
            }
            chain.doFilter(request, response);
        } finally {
            UserContext.clear();
        }
    }

    private LoginUser readFromHeader(HttpServletRequest request) {
        String userId = request.getHeader("X-User-Id");
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        LoginUser user = new LoginUser();
        user.setUserId(userId);
        user.setUsername(request.getHeader("X-User-Name"));
        user.setRealName(decode(request.getHeader("X-Real-Name")));
        user.setOrgId(request.getHeader("X-Org-Id"));
        user.setOrgCode(request.getHeader("X-Org-Code"));
        user.setOrgPath(request.getHeader("X-Org-Path"));
        user.setDataScope(request.getHeader("X-Data-Scope"));
        user.setRoles(splitToSet(request.getHeader("X-Roles")));

        // 优先用网关透传的权限头；头为空（超长被网关丢弃）则按角色回查。
        // 这条回退分支是必须的：超管权限 130+ 条时权限头会撞 8KB 上限，
        // 网关为保证请求能到达会主动不发该头，此时不能把用户当成无权限。
        Set<String> perms = PermissionCodec.decode(request.getHeader("X-Perms"));
        if (perms.isEmpty() && rolePermissionResolver != null && !user.getRoles().isEmpty()) {
            try {
                Set<String> resolved = rolePermissionResolver.permissionsOfRoles(user.getRoles());
                if (resolved != null) {
                    perms = resolved;
                }
            } catch (Exception e) {
                log.warn("按角色加载权限失败，本次按无权限处理 roles={} err={}",
                        user.getRoles(), e.getMessage());
            }
        }
        user.setPermissions(perms);
        return user;
    }

    private LoginUser readFromToken(HttpServletRequest request) {
        if (jwtUtil == null) {
            return null;
        }
        String auth = request.getHeader("Authorization");
        if (!StringUtils.hasText(auth) || !auth.startsWith("Bearer ")) {
            return null;
        }
        try {
            return jwtUtil.parse(auth.substring(7));
        } catch (Exception e) {
            log.debug("JWT 解析失败，按未登录处理: {}", e.getMessage());
            return null;
        }
    }

    private java.util.Set<String> splitToSet(String raw) {
        java.util.Set<String> set = new java.util.HashSet<>();
        if (!StringUtils.hasText(raw)) {
            return set;
        }
        for (String s : raw.split(",")) {
            if (StringUtils.hasText(s)) {
                set.add(s.trim());
            }
        }
        return set;
    }

    private String decode(String raw) {
        if (!StringUtils.hasText(raw)) {
            return raw;
        }
        try {
            return URLDecoder.decode(raw, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return raw;
        }
    }
}
