package com.bank.report.system.metadata.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/** 校验规则历史版本归档 */
@Data
@TableName("SYS_META_RULE_HISTORY")
public class MetaRuleHistory implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String ruleId;
    private String ruleCode;
    private String ruleName;
    private String moduleId;
    private String modelId;
    private String ruleLevel;
    private String targetField;
    private String expression;
    private String errorMessage;
    private String errorLevel;
    private Integer priority;
    private String scriptType;
    private String version;
    private String ruleDesc;
    private Integer status;
    private String remark;
    private String archiveBy;
    private LocalDateTime archiveTime;
}
