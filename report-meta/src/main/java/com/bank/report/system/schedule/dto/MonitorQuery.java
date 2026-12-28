package com.bank.report.system.schedule.dto;

import lombok.Data;

@Data
public class MonitorQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String status;
    private String keyword;
    private String planId;
    private String period;
}
