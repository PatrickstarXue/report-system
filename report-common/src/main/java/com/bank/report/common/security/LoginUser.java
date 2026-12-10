package com.bank.report.common.security;

import lombok.Data;

import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;

/**
 * 当前登录用户上下文对象
 */
@Data
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    private String userId;
    private String username;
    private String realName;
    private String orgId;
    private String orgCode;
    private String orgPath;
    private String dataScope;
    private Set<String> roles = new HashSet<>();
    private Set<String> permissions = new HashSet<>();
    private Long loginTime;

    public boolean isSuperAdmin() {
        return roles != null && roles.contains("SUPER_ADMIN");
    }
}
