package com.bank.report.system.workflow.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class NodeSaveRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String nodeCode;
    private String nodeName;
    private String nodeType;
    /** ROLE / USER / INITIATOR */
    private String assignType;
    /** 角色编码或用户ID，多个用逗号分隔 */
    private String assignValue;
    /** ANY / ALL / RATIO */
    private String approveMode;
    private Integer approveRatio;
    private Integer sortNo;
    private String rejectAction;
    private String rejectNodeCode;
    private Integer timeoutHours;
    private String remark;
}
