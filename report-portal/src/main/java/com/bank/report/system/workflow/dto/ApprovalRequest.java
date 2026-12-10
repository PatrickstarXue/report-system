package com.bank.report.system.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

@Data
public class ApprovalRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "任务ID不能为空")
    private String taskId;
    /** APPROVE / REJECT */
    @NotBlank(message = "审批结果不能为空")
    private String result;
    private String opinion;
}
