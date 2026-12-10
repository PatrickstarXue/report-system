package com.bank.report.common.api.model;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 登录账号 */
    private String username;

    /** BCrypt 密码散列，严禁明文存储 */
    private String password;

    /** 姓名 */
    private String realName;

    /** 所属机构ID */
    private String orgId;

    /** 所属机构编码（冗余，便于权限判断） */
    private String orgCode;

    /** 用户类型：INTERNAL 行内 / EXTERNAL 外部 */
    private String userType;

    private String email;

    private String mobile;

    /** 证件号，SM4 加密存储 */
    private String idCard;

    /** 状态：1 启用 0 停用 */
    private Integer status;

    /** 数据权限范围：ALL/ORG_CHILD/ORG/SELF */
    private String dataScope;

    private LocalDateTime lastLoginTime;

    private String lastLoginIp;

    /** 连续登录失败次数 */
    private Integer loginFailCount;

    /** 锁定截止时间 */
    private LocalDateTime lockedUntil;

    /** 密码更新时间 */
    private LocalDateTime passwordUpdateTime;

    private String remark;
}
