package com.bank.report.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 登录日志
 */
@Data
@TableName("sys_login_log")
public class SysLoginLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String userId;

    private String username;

    private String orgId;

    /** LOGIN / LOGOUT / LOGIN_FAIL */
    private String loginType;

    private String ip;

    private String userAgent;

    /** 1 成功 0 失败 */
    private Integer status;

    private String message;

    private LocalDateTime loginTime;
}
