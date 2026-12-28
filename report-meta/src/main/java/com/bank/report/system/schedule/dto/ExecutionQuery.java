package com.bank.report.system.schedule.dto;

import lombok.Data;

@Data
public class ExecutionQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String jobId;
    private String planId;
    private String runId;
    private String period;
    private String status;
    private String keyword;
}
