package com.bank.report.system.portal.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.bank.report.common.api.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 报送模块与通用功能搭配关系
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_MODULE_FUNC")
public class ModuleFunc extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String moduleId;
    private String funcId;
    private Integer enabled;
    private Integer sortNo;
}
