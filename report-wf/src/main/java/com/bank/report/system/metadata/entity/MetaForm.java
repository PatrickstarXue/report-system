package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_META_FORM")
public class MetaForm extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String moduleId;
    private String formCode;
    private String formType;
    private String fieldCode;
    private String labelText;
    private String componentType;
    private Integer sortNo;
    private Integer colSpan;
    private Integer readonlyFlg;
    private Integer visibleFlg;
    private Integer requiredFlg;
    private String linkRule;
    private String optionsJson;
    private Integer status;
}
