package com.bank.report.sys.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.Set;

/**
 * 登录响应
 */
@Data
public class LoginResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private String token;

    /** 令牌前缀 + 令牌，前端直接放入 Authorization 头 */
    private String authorization;

    private String userId;
    private String username;
    private String realName;
    private String orgId;
    private String orgCode;
    private String orgName;
    private Set<String> roles;
    private Set<String> permissions;

    /** 有效期（分钟） */
    private Long expireIn;

    /** 是否必须修改密码（重置/初始化后的首次登录） */
    private Boolean mustChangePassword;
}
