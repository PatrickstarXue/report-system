package com.bank.report.sys.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.constant.CommonConstants;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.util.JwtUtil;
import com.bank.report.common.util.PasswordUtil;
import com.bank.report.sys.config.SecurityProperties;
import com.bank.report.sys.dto.LoginRequest;
import com.bank.report.sys.dto.LoginResponse;
import com.bank.report.sys.dto.PasswordChangeRequest;
import com.bank.report.sys.entity.SysLoginLog;
import com.bank.report.common.api.model.SysOrg;
import com.bank.report.common.api.model.SysUser;
import com.bank.report.sys.mapper.SysLoginLogMapper;
import com.bank.report.sys.mapper.SysUserMapper;
import com.bank.report.sys.service.AuthService;
import com.bank.report.sys.service.SysOrgService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * 认证服务实现
 */
@Service
public class AuthServiceImpl implements AuthService {

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private SysLoginLogMapper loginLogMapper;

    @Autowired
    private SysOrgService orgService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private com.bank.report.sys.service.LoginProtectionService loginProtectionService;

    @Override
    // 不能加事务：登录失败会抛业务异常，事务回滚会让失败计数与锁定时间无法落库
    public LoginResponse login(LoginRequest request, String ip, String userAgent) {
        String username = request.getUsername() == null ? "" : request.getUsername();
        // IP + 账号双维度限流，防止爆破与批量锁号
        loginProtectionService.checkRateLimit(ip, username);
        if (securityProperties.isCaptchaEnabled()) {
            if (!StringUtils.hasText(request.getCaptchaId()) || !StringUtils.hasText(request.getCaptcha())) {
                writeLoginLog(null, username, "LOGIN_FAIL", ip, userAgent, 0, "缺少验证码");
                throw new BusinessException(ResultCode.PARAM_ERROR, "请输入验证码");
            }
            if (!loginProtectionService.verifyCaptcha(request.getCaptchaId(), request.getCaptcha())) {
                writeLoginLog(null, username, "LOGIN_FAIL", ip, userAgent, 0, "验证码错误或已过期");
                throw new BusinessException(ResultCode.CAPTCHA_INVALID);
            }
        }
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, request.getUsername()));

        if (user == null) {
            writeLoginLog(null, request.getUsername(), "LOGIN_FAIL", ip, userAgent, 0, "用户不存在");
            throw new BusinessException(ResultCode.LOGIN_FAILED);
        }
        if (!CommonConstants.STATUS_ENABLED.equals(user.getStatus())) {
            writeLoginLog(user.getId(), user.getUsername(), "LOGIN_FAIL", ip, userAgent, 0, "账号已停用");
            throw new BusinessException(ResultCode.ACCOUNT_DISABLED);
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now())) {
            writeLoginLog(user.getId(), user.getUsername(), "LOGIN_FAIL", ip, userAgent, 0, "账号已锁定");
            throw new BusinessException(ResultCode.ACCOUNT_LOCKED);
        }
        if (!PasswordUtil.matches(request.getPassword(), user.getPassword())) {
            handleLoginFailure(user, ip, userAgent);
            throw new BusinessException(ResultCode.LOGIN_FAILED);
        }

        user.setLoginFailCount(0);
        user.setLastLoginTime(LocalDateTime.now());
        user.setLastLoginIp(ip);
        userMapper.updateById(user);
        // MyBatis-Plus 默认更新忽略 null，必须用更新包装器显式清空锁定时间
        userMapper.update(Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getLockedUntil, null));

        LoginUser loginUser = buildLoginUser(user);
        String token = jwtUtil.generateToken(loginUser);
        writeLoginLog(user.getId(), user.getUsername(), "LOGIN", ip, userAgent, 1, "登录成功");

        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setAuthorization(securityProperties.getTokenPrefix() + token);
        response.setUserId(user.getId());
        response.setUsername(user.getUsername());
        response.setRealName(user.getRealName());
        response.setOrgId(user.getOrgId());
        response.setOrgCode(user.getOrgCode());
        SysOrg org = orgService.getById(user.getOrgId());
        response.setOrgName(org == null ? null : org.getOrgName());
        response.setRoles(loginUser.getRoles());
        response.setPermissions(loginUser.getPermissions());
        response.setExpireIn(securityProperties.getJwtExpireMinutes());
        response.setMustChangePassword(user.getPasswordUpdateTime() == null);
        return response;
    }

    private void handleLoginFailure(SysUser user, String ip, String userAgent) {
        int failCount = (user.getLoginFailCount() == null ? 0 : user.getLoginFailCount()) + 1;
        user.setLoginFailCount(failCount);
        String message = "密码错误";
        if (failCount >= securityProperties.getPassword().getMaxRetry()) {
            user.setLockedUntil(LocalDateTime.now().plusMinutes(securityProperties.getPassword().getLockMinutes()));
            user.setLoginFailCount(0);
            message = "连续输错密码，账号锁定 " + securityProperties.getPassword().getLockMinutes() + " 分钟";
        }
        userMapper.updateById(user);
        writeLoginLog(user.getId(), user.getUsername(), "LOGIN_FAIL", ip, userAgent, 0, message);
    }

    private LoginUser buildLoginUser(SysUser user) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setRealName(user.getRealName());
        loginUser.setOrgId(user.getOrgId());
        loginUser.setOrgCode(user.getOrgCode());

        SysOrg org = orgService.getById(user.getOrgId());
        loginUser.setOrgPath(org == null ? null : org.getOrgPath());

        Set<String> roleCodes = new HashSet<>(userMapper.selectRoleCodesByUserId(user.getId()));
        Set<String> permissionCodes = new HashSet<>(userMapper.selectPermissionCodesByUserId(user.getId()));
        loginUser.setRoles(roleCodes);
        loginUser.setPermissions(permissionCodes);

        String dataScope = CommonConstants.DATA_SCOPE_ORG;
        if (roleCodes.contains(CommonConstants.SUPER_ADMIN_ROLE)) {
            dataScope = CommonConstants.DATA_SCOPE_ALL;
        } else if (StringUtils.hasText(user.getDataScope())) {
            dataScope = user.getDataScope();
        }
        loginUser.setDataScope(dataScope);
        loginUser.setLoginTime(System.currentTimeMillis());
        return loginUser;
    }

    private void writeLoginLog(String userId, String username, String type, String ip,
                               String userAgent, int status, String message) {
        SysLoginLog log = new SysLoginLog();
        log.setUserId(userId);
        log.setUsername(username);
        log.setLoginType(type);
        log.setIp(ip);
        log.setUserAgent(userAgent);
        log.setStatus(status);
        log.setMessage(message);
        log.setLoginTime(LocalDateTime.now());
        loginLogMapper.insert(log);
    }

    @Autowired(required = false)
    private org.springframework.data.redis.core.StringRedisTemplate stringRedisTemplate;

    @Override
    public void logout(String token) {
        // 退出吊销：把 token 摘要写入 Redis 黑名单，TTL 用 JWT 有效期，
        // 到期待发 token 自然失效后无需继续占位。Redis 故障不影响退出主流程。
        if (org.springframework.util.StringUtils.hasText(token) && stringRedisTemplate != null) {
            try {
                String key = "auth:blacklist:" + sha256(token);
                long ttlMinutes = securityProperties.getJwtExpireMinutes();
                stringRedisTemplate.opsForValue().set(key, "1", ttlMinutes, java.util.concurrent.TimeUnit.MINUTES);
            } catch (Exception e) {
                // 缓存故障降级：本次退出不清 redis，token 将在 exp 后自然失效
                org.slf4j.LoggerFactory.getLogger(AuthServiceImpl.class)
                        .warn("Redis黑名单写入失败，token将于exp后自然失效: {}", e.getMessage());
            }
        }
        UserContext.clear();
    }

    /** token -> SHA-256 十六进制摘要（与网关 TokenBlacklistService 保持一致） */
    private static String sha256(String text) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(PasswordChangeRequest request) {
        LoginUser current = UserContext.require();
        SysUser user = userMapper.selectById(current.getUserId());
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        if (!PasswordUtil.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }
        SecurityProperties.Password policy = securityProperties.getPassword();
        if (!PasswordUtil.checkComplexity(request.getNewPassword(), policy.isComplexity(),
                policy.getMinLength(), policy.getMaxLength())) {
            throw new BusinessException(ResultCode.PASSWORD_WEAK);
        }
        if (PasswordUtil.matches(request.getNewPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "新密码不能与当前密码相同");
        }
        user.setPassword(PasswordUtil.encode(request.getNewPassword()));
        user.setPasswordUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String resetPassword(String userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        String rawPassword = PasswordUtil.generateRandomPassword(12);
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getPassword, PasswordUtil.encode(rawPassword))
                // 置空密码更新时间，下次登录强制修改密码
                .set(SysUser::getPasswordUpdateTime, null)
                .set(SysUser::getLoginFailCount, 0)
                .set(SysUser::getLockedUntil, null));
        return rawPassword;
    }
}
