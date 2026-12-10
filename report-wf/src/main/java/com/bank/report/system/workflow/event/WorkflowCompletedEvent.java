package com.bank.report.system.workflow.event;

import lombok.Data;

import java.io.Serializable;

/**
 * 流程终审事件：由审批引擎发布，业务模块监听后同步自身状态
 */
@Data
public class WorkflowCompletedEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    private String instanceId;
    private String bizId;
    private String bizType;
    /** APPROVED / REJECTED */
    private String result;
    private String opinion;
    private String operatorName;
}
