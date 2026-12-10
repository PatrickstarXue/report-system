package com.bank.report.sys.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户查询条件
 */
@Data
public class UserQuery implements Serializable {

    private static final long serialVersionUID = 1L;

    private String username;
    private String realName;
    private String orgId;

    /** 是否包含下级机构，1 是 0 否 */
    private Integer includeChild;

    private Integer status;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
