package com.bank.report.system.report.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_REPORT_BATCH")
public class ReportBatch extends BaseEntity {
    private String batchNo;
    private String moduleId;
    private String moduleCode;
    private String period;
    private String status;
    private Integer totalCount;
    private Integer errorCount;
    private Integer warningCount;
    private LocalDateTime submitTime;
    private LocalDateTime approveTime;
    private LocalDateTime reportTime;
    private String operatorId;
    private String operatorName;
    private String orgId;
    private String orgCode;
    private String remark;
}
