package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_META_TEMPLATE")
public class MetaTemplate extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String moduleId;
    private String templateCode;
    private String templateName;
    private String fileFormat;
    private String fieldMapping;
    private String namingRule;
    private String packMethod;
    private String protocolConfig;
    private String version;
    private Integer status;
    private String remark;
}
