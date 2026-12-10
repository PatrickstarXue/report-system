package com.bank.report.system.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class DefinitionSaveRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;
    @NotBlank(message = "流程编码不能为空")
    private String defCode;
    @NotBlank(message = "流程名称不能为空")
    private String defName;
    private String bizType;
    private String status;
    private String description;
    private List<NodeSaveRequest> nodes = new ArrayList<>();
}
