package com.bank.report.system.schedule.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_JOB_PLAN_RUN")
public class SysJobPlanRun extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String planId;
    private String planName;
    private String period;
    private String freqType;
    /** SUCCESS / FAILED / RUNNING / NOT_RUN */
    private String status;
    private Integer totalJobs;
    private Integer doneJobs;
    private String triggerType;
    private String graphSnapshot;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long costMs;
    private String message;
    private String operatorId;
    private String operatorName;
}
