package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 报表加工存储过程定义 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_META_PROC")
public class MetaProc extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String procCode;
    private String procName;
    private String modelId;
    private String dbType;
    private String procSql;
    private Integer status;
    private String remark;

    /** 以下为列表展示辅助字段，不落库 */
    @TableField(exist = false)
    private String moduleId;
    @TableField(exist = false)
    private String moduleName;
    @TableField(exist = false)
    private String modelName;
}
