package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_META_FIELD")
public class MetaField extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String modelId;
    private String fieldCode;
    private String fieldName;
    private String dataType;
    private Integer dataLength;
    private Integer dataPrecision;
    private Integer nullable;
    private Integer primaryKeyFlg;
    private String foreignKey;
    private String dictCode;
    private String defaultValue;
    private Integer encryptFlg;
    private String maskType;
    private Integer sortNo;
    private Integer status;
    private String remark;
}
