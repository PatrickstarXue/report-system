package com.bank.report.system.report.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 报表生成列表项：报表模型 + 当期状态 */
@Data
public class ReportGenerateItem {
    private String modelId;
    private String modelCode;
    private String modelName;
    private String tableName;
    private String procName;
    private Integer sortNo;
    private String period;
    private String dataDate;
    private String status;
    private String statusName;
    private Integer rowCount;
    private Boolean hasData;
    /** 该表该期是否已有未处理待办（存在时需先删除才能重新生成并创建待办） */
    private Boolean todoPending;
    /** 该表该期是否已有已办任务（存在时需先删除才能重新生成并创建待办） */
    private Boolean todoHandled;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String message;
}
