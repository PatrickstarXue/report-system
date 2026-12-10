package com.bank.report.system.workflow.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_WF_DELEGATE")
public class WfDelegate extends BaseEntity {
    private String fromUserId;
    private String fromUserName;
    private String toUserId;
    private String toUserName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String status;
    private String reason;
}
