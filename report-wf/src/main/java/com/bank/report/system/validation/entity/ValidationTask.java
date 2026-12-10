package com.bank.report.system.validation.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_VALIDATION_TASK")
public class ValidationTask extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String batchId;
    private String moduleId;
    private String modelId;
    /** 报送期次 YYYYMMDD（按报表+期次校验时写入） */
    private String period;
    /** BATCH 批量 / REALTIME 实时 / SUBMIT 提交前 / PERIOD 按报表期次 */
    private String runMode;
    /** RUNNING / SUCCESS / FAILED */
    private String status;
    private Integer totalCount;
    private Integer checkCount;
    private Integer errorCount;
    private Integer warnCount;
    private Integer infoCount;
    private Long costMs;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String operatorId;
    private String operatorName;
    private String message;
}
