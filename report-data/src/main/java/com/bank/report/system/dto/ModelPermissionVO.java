package com.bank.report.system.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 单个报表模型的表级权限（供角色授权界面回显）
 */
@Data
public class ModelPermissionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String modelId;
    private String modelCode;
    private String modelName;
    private String moduleId;
    private String moduleName;
    private String tableName;
    private List<String> actions;
}
