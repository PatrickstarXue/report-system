package com.bank.report.common.api.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 角色-报表模型操作权限（表级权限）
 * ACTION: GENERATE 生成 / FILL 填报 / QUERY 查询 / APPROVE 审批
 */
@Data
@TableName("sys_role_model_permission")
public class SysRoleModelPermission implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String roleId;

    private String modelId;

    private String action;

    private Integer status;
}
