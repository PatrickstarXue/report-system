package com.bank.report.sys.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.List;

/**
 * 角色权限授予请求
 */
@Data
public class PermissionGrantRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "角色ID不能为空")
    private String roleId;

    private List<String> permissionIds;
}
