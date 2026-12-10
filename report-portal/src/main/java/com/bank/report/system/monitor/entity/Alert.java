package com.bank.report.system.monitor.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 监控预警记录 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_ALERT")
public class Alert extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String alertNo;
    private String indicator;
    private String alertLevel;
    private String alertTitle;
    private String alertContent;
    private String moduleId;
    private String moduleName;
    private String period;
    /** 关联业务主键，如 模型ID|期次 */
    private String bizId;
    private String bizType;
    private String metricValue;
    private String threshold;
    /** OPEN待处理 / ACK已确认 / IGNORED已忽略 / CLOSED已关闭 */
    private String status;
    private String handleBy;
    private LocalDateTime handleTime;
    private String handleRemark;
    private String scanBatch;
}
