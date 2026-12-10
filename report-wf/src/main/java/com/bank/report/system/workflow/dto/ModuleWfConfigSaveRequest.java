package com.bank.report.system.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.List;

/**
 * 模块审批流程配置保存请求
 */
@Data
public class ModuleWfConfigSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "模块ID不能为空")
    private String moduleId;

    /** 审批节点（经办节点固定，不在此列表） */
    private List<Node> nodes;

    @Data
    public static class Node implements Serializable {
        private String nodeCode;
        private String nodeName;
        private String assignType;
        private String assignValue;
        private String approveMode;
        private Integer approveRatio;
        private String rejectAction;
        private Integer timeoutHours;
        private Integer sortNo;
    }
}
