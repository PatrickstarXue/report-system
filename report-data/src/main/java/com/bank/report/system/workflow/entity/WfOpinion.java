package com.bank.report.system.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("SYS_WF_OPINION")
public class WfOpinion implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String instanceId;
    private String taskId;
    private String nodeCode;
    private String nodeName;
    private String approverId;
    private String approverName;
    private String result;
    private String opinion;
    private LocalDateTime createTime;
}
