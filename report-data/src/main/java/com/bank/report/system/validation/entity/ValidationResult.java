package com.bank.report.system.validation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("SYS_VALIDATION_RESULT")
public class ValidationResult implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String taskId;
    private String batchId;
    /** 报送期次 YYYYMMDD（按报表+期次校验时写入） */
    private String period;
    private String moduleId;
    private String modelId;
    private String dataId;
    private Integer rowNo;
    private String ruleId;
    private String ruleCode;
    private String ruleName;
    private String ruleLevel;
    private String fieldCode;
    private String fieldValue;
    private String errorLevel;
    private String errorMsg;
    private String suggestion;
    private String runMode;
    /** OPEN / FIXED / IGNORED */
    private String status;
    private String handleBy;
    private LocalDateTime handleTime;
    private LocalDateTime createTime;
    @TableLogic
    private Integer deleted;
}
