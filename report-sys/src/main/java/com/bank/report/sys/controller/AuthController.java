package com.bank.report.sys.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.sys.dto.CaptchaVO;
import com.bank.report.sys.dto.LoginRequest;
import com.bank.report.sys.dto.LoginResponse;
import com.bank.report.sys.dto.PasswordChangeRequest;
import com.bank.report.sys.interceptor.AuthInterceptor;
import com.bank.report.sys.service.AuthService;
import com.bank.report.sys.service.LoginProtectionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/**
 * 认证接口
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @Autowired
    private LoginProtectionService loginProtectionService;

    @GetMapping("/captcha")
    public Result<CaptchaVO> captcha() {
        return Result.ok(loginProtectionService.generateCaptcha());
    }

    @PostMapping("/login")
    @AuditLog(module = "统一认证", operation = "用户登录", type = "LOGIN")
    public Result<LoginResponse> login(@RequestBody @Validated LoginRequest request,
                                       HttpServletRequest servletRequest) {
        String ip = AuthInterceptor.clientIp(servletRequest);
        String userAgent = servletRequest.getHeader("User-Agent");
        return Result.ok(authService.login(request, ip, userAgent));
    }

    @PostMapping("/logout")
    @AuditLog(module = "统一认证", operation = "用户退出", type = "OTHER")
    public Result<Void> logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        String token = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring(7) : authorization;
        authService.logout(token);
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<Object> me() {
        return Result.ok(com.bank.report.common.security.UserContext.get());
    }

    @PutMapping("/password")
    @AuditLog(module = "统一认证", operation = "修改密码", type = "UPDATE")
    public Result<Void> changePassword(@RequestBody @Validated PasswordChangeRequest request) {
        authService.changePassword(request);
        return Result.ok();
    }

    @PostMapping("/reset/{userId}")
    @RequirePermission("system:user:reset")
    @AuditLog(module = "统一认证", operation = "重置密码", type = "UPDATE")
    public Result<String> resetPassword(@PathVariable("userId") String userId) {
        return Result.ok(authService.resetPassword(userId));
    }
}
