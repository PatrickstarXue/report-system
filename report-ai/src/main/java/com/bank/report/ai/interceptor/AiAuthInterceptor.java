package com.bank.report.ai.interceptor;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * AI 服务鉴权拦截器。
 *
 * 安全前提：本服务只接受经网关转发的请求。网关 JwtAuthGlobalFilter 验签后写入
 * X-User-Id 等头；直连本服务端口（绕过网关）不会带这些头，一律拒绝，
 * 从而封堵「直连 8816 无鉴权调用模型」的问题。
 *
 * 用户上下文（UserContext）由 common-web 的 GatewayHeaderAuthFilter 依据同一批头装配。
 */
@Component
public class AiAuthInterceptor implements HandlerInterceptor {

    public static final String HEADER_USER_ID = "X-User-Id";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String userId = request.getHeader(HEADER_USER_ID);
        if (!StringUtils.hasText(userId)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或请求未经过网关");
        }
        return true;
    }
}
