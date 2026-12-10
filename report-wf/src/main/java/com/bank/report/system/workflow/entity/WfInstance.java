package com.bank.report.system.workflow.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_WF_INSTANCE")
public class WfInstance extends BaseEntity {
    private String defId;
    private String versionId;
    private String bizId;
    private String bizType;
    private String title;
    private String initiatorId;
    private String initiatorName;
    private String orgId;
    private String orgCode;
    private String status;
    private String currentNodeId;
    private String currentNodeCode;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
