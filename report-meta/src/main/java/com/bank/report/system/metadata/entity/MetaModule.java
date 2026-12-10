package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_META_MODULE")
public class MetaModule extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String moduleCode;
    private String moduleName;
    /** 英文简称，用于业务表名与存储过程前缀，如 FAL/FCASH */
    private String shortName;
    private String regulator;
    private String regBasis;
    private String reportCycle;
    private String deadline;
    private String respRole;
    private Integer status;
    private String remark;
}
