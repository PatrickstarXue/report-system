package com.bank.report.ai.interceptor;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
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
 * AI 服务鉴权拦截器。
 *
 * 安全前提：
 *   1) 本服务 trust-header=false，GatewayHeaderAuthFilter 会校验 Authorization 中的 JWT
 *      并写入 UserContext；直连 8816 伪造 X-User-Id/X-Roles 不会被采信。
 *   2) 业务接口统一标注 @RequirePermission；智能协同对所有登录用户开放（ai:use），
 *      非超管用户仍需通过注解校验，防止后续收紧权限时遗漏。
 */
@Component
public class AiAuthInterceptor implements HandlerInterceptor {

    public static final String HEADER_USER_ID = "X-User-Id";

    /** 对全部登录用户开放的能力码 */
    private static final Set<String> OPEN_TO_LOGIN_CODES = new HashSet<>(Arrays.asList(
            "ai:use", "portal:view"));

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        LoginUser user = UserContext.get();
        if (user == null || !StringUtils.hasText(user.getUserId())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或请求未经过网关");
        }
        if (handler instanceof HandlerMethod) {
            HandlerMethod handlerMethod = (HandlerMethod) handler;
            RequirePermission annotation = handlerMethod.getMethodAnnotation(RequirePermission.class);
            if (annotation == null) {
                annotation = handlerMethod.getBeanType().getAnnotation(RequirePermission.class);
            }
            if (annotation != null && annotation.value().length > 0 && !user.isSuperAdmin()) {
                Set<String> permissions = user.getPermissions();
                if (permissions == null) {
                    permissions = new HashSet<>();
                }
                String[] required = annotation.value();
                boolean allOpen = Arrays.stream(required).allMatch(OPEN_TO_LOGIN_CODES::contains);
                boolean passed;
                if (allOpen) {
                    passed = true;
                } else {
                    final Set<String> perms = permissions;
                    passed = annotation.requireAll()
                            ? Arrays.stream(required).allMatch(perms::contains)
                            : Arrays.stream(required).anyMatch(perms::contains);
                }
                if (!passed) {
                    throw new BusinessException(ResultCode.FORBIDDEN);
                }
            }
        }
        return true;
    }
}
