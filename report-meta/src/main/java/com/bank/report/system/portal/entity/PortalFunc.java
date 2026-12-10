package com.bank.report.system.portal.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.bank.report.common.api.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 模块通用功能字典
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_PORTAL_FUNC")
public class PortalFunc extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String funcCode;
    private String funcName;
    private String category;
    private String menuPath;
    private String icon;
    private Integer sortNo;
    private Integer status;
    private String remark;
}
