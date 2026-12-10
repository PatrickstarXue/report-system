package com.bank.report.system.report.dto;

import lombok.Data;

import java.util.List;

@Data
public class ReportQuery {
    private String moduleId;
    private String modelId;
    private String periodStart;
    private String periodEnd;
    private String orgName;
    private String column;
    private String keyword;
    /** 多字段筛选条件（AND 组合） */
    private List<ReportFilter> filters;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
