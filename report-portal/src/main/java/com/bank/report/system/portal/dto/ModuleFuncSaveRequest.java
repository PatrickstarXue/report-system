package com.bank.report.system.portal.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 模块功能搭配保存请求
 */
@Data
public class ModuleFuncSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "模块不能为空")
    private String moduleId;

    private List<String> funcIds = new ArrayList<>();
}
