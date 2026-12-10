package com.bank.report.system.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("SYS_WF_HISTORY")
public class WfHistory implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String instanceId;
    private String nodeId;
    private String nodeCode;
    private String nodeName;
    private String action;
    private String fromNode;
    private String toNode;
    private String operatorId;
    private String operatorName;
    private String opinion;
    private LocalDateTime createTime;
}
