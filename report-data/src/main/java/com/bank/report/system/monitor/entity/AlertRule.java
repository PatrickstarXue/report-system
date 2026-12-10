package com.bank.report.system.monitor.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 监控预警指标配置（固定指标，阈值可调） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_ALERT_RULE")
public class AlertRule extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String indicator;
    private String indicatorName;
    private String metricDesc;
    private String threshold;
    private String alertLevel;
    private Integer enabled;
    private Integer sortNo;
    private String remark;
}
