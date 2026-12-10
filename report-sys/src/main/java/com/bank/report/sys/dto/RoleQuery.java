package com.bank.report.sys.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 角色查询条件
 */
@Data
public class RoleQuery implements Serializable {

    private static final long serialVersionUID = 1L;

    private String roleCode;
    private String roleName;
    private Integer status;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
