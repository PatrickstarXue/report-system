package com.bank.report.sys.service;

import com.bank.report.sys.dto.LoginRequest;
import com.bank.report.sys.dto.LoginResponse;
import com.bank.report.sys.dto.PasswordChangeRequest;

/**
 * 认证服务
 */
public interface AuthService {

    /** 登录认证，返回 JWT 令牌及用户权限信息 */
    LoginResponse login(LoginRequest request, String ip, String userAgent);

    /** 退出登录：把 token 摘要写入 Redis 黑名单（token 为 null 时仅清上下文） */
    void logout(String token);

    /** 修改当前用户密码 */
    void changePassword(PasswordChangeRequest request);

    /** 管理员重置指定用户密码为随机一次性强口令，返回明文供管理员转交 */
    String resetPassword(String userId);
}
