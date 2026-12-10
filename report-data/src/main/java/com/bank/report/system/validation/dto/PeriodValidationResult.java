package com.bank.report.system.validation.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/** 单张报表按期次校验结果 */
@Data
public class PeriodValidationResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private String modelId;
    private String modelName;
    private String period;
    /** PASSED / FAILED */
    private String status;
    private int errorCount;
    private int warnCount;
    private String taskId;
    private LocalDateTime endTime;
}
