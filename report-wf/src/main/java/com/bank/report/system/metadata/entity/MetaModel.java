package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_META_MODEL")
public class MetaModel extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String moduleId;
    private String modelCode;
    private String modelName;
    private String tableType;
    private String tableName;
    private String parentModelId;
    private String relKey;
    private String dataLayer;
    /** 关联的加工存储过程 ID（SYS_META_PROC.ID） */
    private String procId;
    private String partitionField;
    private Integer sortNo;
    private Integer status;
    private String remark;
}
