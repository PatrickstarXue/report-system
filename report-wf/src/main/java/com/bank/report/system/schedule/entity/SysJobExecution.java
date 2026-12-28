package com.bank.report.system.schedule.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_JOB_EXECUTION")
public class SysJobExecution extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String jobId;
    private String jobName;
    private String jobType;
    private String planId;
    private String runId;
    private String period;
    private String triggerType;
    private String status;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long costMs;
    private String message;
    private String operatorId;
    private String operatorName;
}
