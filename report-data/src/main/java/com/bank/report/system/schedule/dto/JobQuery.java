package com.bank.report.system.schedule.dto;

import lombok.Data;

@Data
public class JobQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String keyword;
    private Integer status;
    private String jobType;
    private String category;
}
