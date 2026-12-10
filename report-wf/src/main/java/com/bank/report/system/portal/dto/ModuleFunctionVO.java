package com.bank.report.system.portal.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 模块内的通用功能视图
 */
@Data
public class ModuleFunctionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String funcId;
    private String funcCode;
    private String funcName;
    private String category;
    private String path;
    private String icon;
    private Integer enabled;
    private Integer sortNo;
}
