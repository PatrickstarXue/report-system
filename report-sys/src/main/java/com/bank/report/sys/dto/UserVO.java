package com.bank.report.sys.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户视图对象（不含密码等敏感字段）
 */
@Data
public class UserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String username;
    private String realName;
    private String orgId;
    private String orgCode;
    private String orgName;
    private String userType;
    private String email;
    private String mobile;
    private String idCardMasked;
    private Integer status;
    private String dataScope;
    private LocalDateTime lastLoginTime;
    private LocalDateTime createTime;
    private List<String> roleNames;
}
