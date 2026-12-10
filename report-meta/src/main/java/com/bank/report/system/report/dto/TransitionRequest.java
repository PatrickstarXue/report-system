package com.bank.report.system.report.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

@Data
public class TransitionRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "批次不能为空")
    private String batchId;

    @NotBlank(message = "目标状态不能为空")
    private String toStatus;

    private String opinion;
}
