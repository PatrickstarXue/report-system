package com.bank.report.system.workflow.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_WF_TASK")
public class WfTask extends BaseEntity {
    private String instanceId;
    private String nodeId;
    private String nodeCode;
    private String nodeName;
    private String assigneeId;
    private String assigneeName;
    private String status;
    private String opinion;
    private LocalDateTime approveTime;
    private LocalDateTime dueTime;
    private String delegateFrom;
    private Integer sortNo;
}
