package com.bank.report.system.interceptor;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.util.JwtUtil;
import com.bank.report.system.config.SecurityProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 统一鉴权拦截器：解析 JWT + 功能权限校验
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    /**
     * 对所有登录用户开放的权限码：总地图本身只展示入口，
     * 具体模块/功能是否可见由门户服务按表级权限在返回值中隐藏。
     */
    private static final Set<String> OPEN_TO_LOGIN_CODES = new HashSet<>(Arrays.asList(
            "portal:view"
    ));

    /**
     * 历史遗留的粗粒度报送业务 API 权限码。这些码从未在授权界面暴露、
     * 库中也不存在，导致通过界面授权的角色全部被 403 拦截。
     * 兼容策略：拥有任意模块级功能权限（func: / menu:function:）即视为通过，
     * 精确的数据权限由服务层表级权限校验（GENERATE/FILL/QUERY/APPROVE）兜底。
     */
    private static final Set<String> LEGACY_BIZ_CODES = new HashSet<>(Arrays.asList(
            "workflow:task:list", "workflow:task:edit", "workflow:task:approve",
            "workflow:instance:list",
            "report:batch:list", "report:batch:edit",
            "module:collect:report",
            // 文件与报文管理：跨 9 个模块通用，实际可见性由当前模块的
            // func:<MODULE>:FILE_MANAGE 决定，这里不单独设全局码
            "file:upload", "file:query", "file:download", "file:delete",
            // 监控预警/差错处理：菜单可见性由 menu:monitor:* 控制，操作细粒度权限
            // 尚未在权限表铺开，这里统一按「有任一模块功能权限」放行
            "monitor:alert:query", "monitor:alert:handle", "monitor:alert:rule",
            "monitor:alert:scan",
            "monitor:error:query", "monitor:error:edit", "monitor:error:handle"
    ));

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private SecurityProperties securityProperties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        String authorization = request.getHeader("Authorization");
        if (!StringUtils.hasText(authorization)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        String prefix = securityProperties.getTokenPrefix();
        String token = authorization.startsWith(prefix) ? authorization.substring(prefix.length()) : authorization;
        if (!StringUtils.hasText(token)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        LoginUser loginUser = jwtUtil.parse(token);
        UserContext.set(loginUser);

        HandlerMethod handlerMethod = (HandlerMethod) handler;
        RequirePermission annotation = handlerMethod.getMethodAnnotation(RequirePermission.class);
        if (annotation == null) {
            annotation = handlerMethod.getBeanType().getAnnotation(RequirePermission.class);
        }
        if (annotation != null && annotation.value().length > 0 && !loginUser.isSuperAdmin()) {
            Set<String> permissions = loginUser.getPermissions();
            if (permissions == null) {
                throw new BusinessException(ResultCode.FORBIDDEN);
            }
            String[] required = annotation.value();
            boolean allOpen = Arrays.stream(required).allMatch(OPEN_TO_LOGIN_CODES::contains);
            boolean allLegacyBiz = Arrays.stream(required).allMatch(LEGACY_BIZ_CODES::contains);
            boolean passed;
            if (allOpen) {
                passed = true;
            } else if (allLegacyBiz) {
                // 拥有任一模块级功能权限即放行；无权限用户仍被拦截
                passed = permissions.stream()
                        .anyMatch(p -> p != null && (p.startsWith("func:") || p.startsWith("menu:function:")));
            } else {
                passed = annotation.requireAll()
                        ? Arrays.stream(required).allMatch(permissions::contains)
                        : Arrays.stream(required).anyMatch(permissions::contains);
            }
            if (!passed) {
                throw new BusinessException(ResultCode.FORBIDDEN);
            }
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }

    /** 从请求中提取真实客户端IP */
    public static String clientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (!StringUtils.hasText(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (!StringUtils.hasText(ip)) {
            ip = request.getRemoteAddr();
        }
        if (StringUtils.hasText(ip) && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}
