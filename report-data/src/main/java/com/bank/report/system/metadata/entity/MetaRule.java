package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_META_RULE")
public class MetaRule extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String moduleId;
    /** 数据模型ID，为空表示作用于模块下全部模型 */
    private String modelId;
    private String ruleCode;
    private String ruleName;
    private String ruleLevel;
    private String targetField;
    private String expression;
    private String errorMessage;
    /** 规则描述 */
    private String ruleDesc;
    private String errorLevel;
    private Integer priority;
    private String scriptType;
    private String version;
    private Integer status;
    private String remark;
}
