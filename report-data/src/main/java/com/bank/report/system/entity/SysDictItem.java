package com.bank.report.system.entity;

import com.bank.report.common.api.model.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据字典项
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_item")
public class SysDictItem extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 所属字典编码 */
    private String dictCode;

    /** 字典项值 */
    private String itemValue;

    /** 字典项标签 */
    private String itemLabel;

    private Integer sortNo;

    private Integer status;

    private String remark;
}
