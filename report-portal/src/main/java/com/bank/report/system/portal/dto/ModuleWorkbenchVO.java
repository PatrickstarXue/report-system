package com.bank.report.system.portal.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 模块工作区视图
 */
@Data
public class ModuleWorkbenchVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String moduleId;
    private String moduleCode;
    private String moduleName;
    private String regulator;
    private String reportCycle;
    private Integer status;
    private List<ModuleFunctionVO> functions = new ArrayList<>();
}
