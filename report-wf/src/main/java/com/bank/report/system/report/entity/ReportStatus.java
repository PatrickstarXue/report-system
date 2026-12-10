package com.bank.report.system.report.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("SYS_REPORT_STATUS")
public class ReportStatus implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    @TableField("BATCH_ID")
    private String batchId;
    @TableField("FROM_STATUS")
    private String fromStatus;
    @TableField("TO_STATUS")
    private String toStatus;
    @TableField("OPERATOR_ID")
    private String operatorId;
    @TableField("OPERATOR_NAME")
    private String operatorName;
    private String opinion;
    @TableField("CREATE_TIME")
    private LocalDateTime createTime;
}
