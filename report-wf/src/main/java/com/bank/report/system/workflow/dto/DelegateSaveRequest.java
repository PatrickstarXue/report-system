package com.bank.report.system.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class DelegateSaveRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "被委托人不能为空")
    private String toUserId;
    private String toUserName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String reason;
}
