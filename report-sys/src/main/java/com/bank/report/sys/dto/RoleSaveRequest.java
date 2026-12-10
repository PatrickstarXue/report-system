package com.bank.report.sys.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 新增/编辑角色请求
 */
@Data
public class RoleSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    @NotBlank(message = "角色编码不能为空")
    private String roleCode;

    @NotBlank(message = "角色名称不能为空")
    private String roleName;

    private String roleType;

    private String dataScope;

    private Integer status;

    private String remark;
}
