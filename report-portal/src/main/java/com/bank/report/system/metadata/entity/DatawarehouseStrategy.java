package com.bank.report.system.metadata.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_DATAWAREHOUSE_STRATEGY")
public class DatawarehouseStrategy extends BaseEntity {
    private String strategyName;
    private String strategyDesc;
    private String dbType;
    private String sqlType;
    private String sqlText;
    private String paramText;
    private Integer status;
}
