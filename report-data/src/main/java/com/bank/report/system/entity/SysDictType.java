package com.bank.report.system.entity;

import com.bank.report.common.api.model.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据字典类型
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_type")
public class SysDictType extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 字典编码，如 CURRENCY */
    private String dictCode;

    /** 字典名称 */
    private String dictName;

    private Integer status;

    private String remark;
}
