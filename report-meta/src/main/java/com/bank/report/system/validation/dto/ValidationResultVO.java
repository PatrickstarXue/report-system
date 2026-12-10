package com.bank.report.system.validation.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ValidationResultVO {
    private String id;
    private String taskId;
    private String modelId;
    private String ruleCode;
    private String ruleName;
    private String period;
    private String tableName;
    private String modelName;
    private String fieldCode;
    private String fieldValue;
    private String errorMsg;
    private String suggestion;
    /** 不通过条数；已通过/未校验为 0 */
    private Integer errorCount;
    private String errorLevel;
    private String ruleVersion;
    /** 处理状态（打标）：OPEN 待处理 / FIXED 已修复 / IGNORED 已忽略 */
    private String status;
    /** 校验状态：PASSED 已通过 / FAILED 未通过 / NOT_CHECKED 未校验 */
    private String validationStatus;
    private Integer rowNo;
    private String ruleLevel;
    private String runMode;
    private LocalDateTime createTime;
}
