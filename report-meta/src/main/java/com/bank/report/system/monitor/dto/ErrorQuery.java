package com.bank.report.system.monitor.dto;

import lombok.Data;

/** 差错列表查询条件 */
@Data
public class ErrorQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String moduleId;
    private String modelId;
    private String period;
    private String status;
    private String errorType;
    private String errorLevel;
    private String source;
    private String assigneeId;
    private String keyword;
    /** 只看未关闭（OPEN/ASSIGNED/HANDLING） */
    private Boolean onlyOpen;
}
