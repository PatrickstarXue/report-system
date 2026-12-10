package com.bank.report.system.report.dto;

import lombok.Data;

@Data
public class ReapplyQuery {
    private String moduleId;
    private String modelName;
    private String periodStart;
    private String periodEnd;
    private String orgName;
    /** INITIAL 初报 / REPEAT 重报 */
    private String reportType;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
