package com.bank.report.system.workflow.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 模块自定义审批节点配置（经办节点固定，不在此配置）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_MODULE_WF_CONFIG")
public class ModuleWfConfig extends BaseEntity {
    private String moduleId;
    private String versionId;
    private String nodeCode;
    private String nodeName;
    private Integer sortNo;
    private String assignType;
    private String assignValue;
    private String approveMode;
    private Integer approveRatio;
    private String rejectAction;
    private Integer timeoutHours;
    private Integer status;
}
