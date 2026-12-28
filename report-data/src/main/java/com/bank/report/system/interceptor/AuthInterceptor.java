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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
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
     * 历史遗留接口权限码 -> 允许的细粒度授权规则。
     *
     * 旧逻辑只要有任意 func: 权限即放行全部遗留接口（审批、删除、差错处理等），
     * 等于 @RequirePermission 形同虚设。现在按能力精确映射：
     *   - "func:*:<CAPABILITY>"：要求用户实际拥有某个模块的该功能权限 func:<MODULE>:<CAPABILITY>
     *   - 其它字符串：要求精确拥有该权限码（如 menu:monitor:alert）
     * 具体数据范围/表级权限仍由服务层校验兜底。
     */
    private static final Map<String, Set<String>> LEGACY_CAPABILITY_RULES = new HashMap<>();

    static {
        // 审批/待办：仅具备待办、已办或重报处理能力的人可查看与操作
        Set<String> taskCaps = new HashSet<>(Arrays.asList(
                "func:*:PROCESS_TODO", "func:*:PROCESS_DONE", "func:*:PROCESS_REAPPLY"));
        LEGACY_CAPABILITY_RULES.put("workflow:task:list", taskCaps);
        LEGACY_CAPABILITY_RULES.put("workflow:task:edit", taskCaps);
        LEGACY_CAPABILITY_RULES.put("workflow:instance:list", taskCaps);
        // 审批动作仅限具备待办处理能力的人
        LEGACY_CAPABILITY_RULES.put("workflow:task:approve",
                new HashSet<>(Arrays.asList("func:*:PROCESS_TODO")));
        // 报表查询类
        LEGACY_CAPABILITY_RULES.put("report:batch:list", new HashSet<>(Arrays.asList(
                "func:*:QUERY_REPORT", "func:*:VALIDATE_RESULT", "func:*:RECORD_COUNT_COMPARE")));
        // 报表写入/生成/校验类
        LEGACY_CAPABILITY_RULES.put("report:batch:edit", new HashSet<>(Arrays.asList(
                "func:*:COLLECT_DATA", "func:*:COLLECT_REPORT", "func:*:VALIDATE_RULE",
                "func:*:VALIDATE_RESULT", "func:*:PROCESS_TODO", "func:*:PROCESS_DONE",
                "func:*:PROCESS_REAPPLY")));
        // 数据采集/报表生成/重报
        LEGACY_CAPABILITY_RULES.put("module:collect:report", new HashSet<>(Arrays.asList(
                "func:*:COLLECT_DATA", "func:*:COLLECT_REPORT", "func:*:PROCESS_REAPPLY")));
        // 文件与报文：限定为模块内具备「文件与报文」功能权限
        Set<String> fileCaps = new HashSet<>(Arrays.asList("func:*:FILE_MANAGE"));
        LEGACY_CAPABILITY_RULES.put("file:upload", fileCaps);
        LEGACY_CAPABILITY_RULES.put("file:query", fileCaps);
        LEGACY_CAPABILITY_RULES.put("file:download", fileCaps);
        LEGACY_CAPABILITY_RULES.put("file:delete", fileCaps);
        // 监控预警 / 差错处理：按菜单授权
        Set<String> alertCaps = new HashSet<>(Arrays.asList("menu:monitor:alert"));
        LEGACY_CAPABILITY_RULES.put("monitor:alert:query", alertCaps);
        LEGACY_CAPABILITY_RULES.put("monitor:alert:handle", alertCaps);
        LEGACY_CAPABILITY_RULES.put("monitor:alert:rule", alertCaps);
        LEGACY_CAPABILITY_RULES.put("monitor:alert:scan", alertCaps);
        Set<String> errorCaps = new HashSet<>(Arrays.asList("menu:monitor:error"));
        LEGACY_CAPABILITY_RULES.put("monitor:error:query", errorCaps);
        LEGACY_CAPABILITY_RULES.put("monitor:error:edit", errorCaps);
        LEGACY_CAPABILITY_RULES.put("monitor:error:handle", errorCaps);
    }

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
            boolean passed;
            if (allOpen) {
                passed = true;
            } else {
                passed = annotation.requireAll()
                        ? Arrays.stream(required).allMatch(code -> isGranted(permissions, code))
                        : Arrays.stream(required).anyMatch(code -> isGranted(permissions, code));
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


    private static boolean isGranted(Set<String> permissions, String code) {
        if (permissions == null || permissions.isEmpty()) {
            return false;
        }
        if (permissions.contains(code)) {
            return true;
        }
        Set<String> rules = LEGACY_CAPABILITY_RULES.get(code);
        if (rules == null) {
            return false;
        }
        for (String rule : rules) {
            if (matchesRule(permissions, rule)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesRule(Set<String> permissions, String rule) {
        if (rule.startsWith("func:*:")) {
            String suffix = rule.substring("func:*".length());
            for (String p : permissions) {
                if (p != null && p.startsWith("func:") && p.endsWith(suffix)) {
                    int sep = p.indexOf(':', 5);
                    if (sep > 5 && sep == p.length() - suffix.length()) {
                        return true;
                    }
                }
            }
            return false;
        }
        return permissions.contains(rule);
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
