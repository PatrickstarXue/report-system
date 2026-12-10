package com.bank.report.system.report.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("SYS_DATA_CHANGE")
public class DataChange implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    @TableField("BATCH_ID")
    private String batchId;
    @TableField("MODEL_ID")
    private String modelId;
    @TableField("DATA_ID")
    private String dataId;
    @TableField("CHANGE_TYPE")
    private String changeType;
    @TableField("BEFORE_JSON")
    private String beforeJson;
    @TableField("AFTER_JSON")
    private String afterJson;
    @TableField("OPERATOR_ID")
    private String operatorId;
    @TableField("OPERATOR_NAME")
    private String operatorName;
    @TableField("CREATE_TIME")
    private LocalDateTime createTime;
}
