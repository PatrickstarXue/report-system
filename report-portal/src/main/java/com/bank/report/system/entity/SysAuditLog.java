package com.bank.report.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 操作审计日志（仅追加，不可修改删除）
 */
@Data
@TableName("sys_audit_log")
public class SysAuditLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String module;

    private String operation;

    /** INSERT/UPDATE/DELETE/QUERY/LOGIN/OTHER */
    private String opType;

    private String method;

    /** 请求参数 JSON（已脱敏） */
    private String params;

    private String userId;

    private String username;

    private String orgId;

    private String ip;

    private String userAgent;

    /** 是否成功：1 是 0 否 */
    private Integer success;

    private String errorMsg;

    private Long costMs;

    @TableField("create_time")
    private LocalDateTime createTime;
}
