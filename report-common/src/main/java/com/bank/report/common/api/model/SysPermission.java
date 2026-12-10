package com.bank.report.common.api.model;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 权限表（菜单/按钮/API）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_permission")
public class SysPermission extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String parentId;

    /** 权限编码，如 system:user:add */
    private String permCode;

    /** 权限名称 */
    private String permName;

    /** 权限类型：MENU 菜单 / BUTTON 按钮 / API 接口 */
    private String permType;

    /** 前端路由路径 */
    private String menuPath;

    /** 前端组件路径 */
    private String componentPath;

    private String icon;

    private Integer sortNo;

    /** 是否可见：1 是 0 否 */
    private Integer visibleFlag;

    /** 状态：1 启用 0 停用 */
    private Integer status;

    private String remark;
}
