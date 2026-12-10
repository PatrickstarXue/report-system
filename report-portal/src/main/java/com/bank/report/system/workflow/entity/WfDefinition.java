package com.bank.report.system.workflow.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_WF_DEFINITION")
public class WfDefinition extends BaseEntity {
    private String defCode;
    private String defName;
    private String bizType;
    private String status;
    private String currentVersion;
    private String description;
}
