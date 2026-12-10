package com.bank.report.system.report.dto;

import lombok.Data;

/** 单张报表生成结果 */
@Data
public class ReportGenerateRunResult {
    private String modelId;
    private String modelName;
    private String status;
    private String statusName;
    private String message;
    private Integer rowCount;
    /** 本次创建的待办数量（createTodo=true 时） */
    private Integer todoCount;
}
