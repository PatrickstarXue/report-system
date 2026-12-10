package com.bank.report.common.api.model;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class SysRole extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 角色编码，如 SUPER_ADMIN */
    private String roleCode;

    /** 角色名称 */
    private String roleName;

    /** 角色类型：SYSTEM 内置 / BUSINESS 业务 */
    private String roleType;

    /** 数据权限范围：ALL/ORG_CHILD/ORG/SELF */
    private String dataScope;

    /** 状态：1 启用 0 停用 */
    private Integer status;

    private String remark;
}
