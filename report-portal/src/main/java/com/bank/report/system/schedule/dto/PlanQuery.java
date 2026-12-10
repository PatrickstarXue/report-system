package com.bank.report.system.schedule.dto;

import lombok.Data;

@Data
public class PlanQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String keyword;
    private String jobId;
    private Integer status;
}
