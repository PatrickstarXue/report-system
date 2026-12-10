package com.bank.report.system.workflow.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_WF_NODE")
public class WfNode extends BaseEntity {
    private String versionId;
    private String nodeCode;
    private String nodeName;
    private String nodeType;
    private String assignType;
    private String assignValue;
    private String approveMode;
    private Integer approveRatio;
    private Integer sortNo;
    private String rejectAction;
    private String rejectNodeCode;
    private Integer timeoutHours;
    private String remark;
}
