package com.bank.report.system.schedule.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_JOB_PLAN")
public class SysJobPlan extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String planCode;
    private String planName;
    private String jobId;
    private String freqType;
    private Integer intervalValue;
    private String runTime;
    private Integer dayOfMonth;
    private String cronExpression;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime nextRunTime;
    private LocalDateTime lastRunTime;
    private Integer status;
    private String remark;
    /** 多作业编排 DAG JSON */
    private String graphDef;
}
