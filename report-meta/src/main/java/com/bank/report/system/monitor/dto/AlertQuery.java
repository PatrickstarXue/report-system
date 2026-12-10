package com.bank.report.system.monitor.dto;

import lombok.Data;

/** 预警列表查询条件 */
@Data
public class AlertQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String indicator;
    private String alertLevel;
    private String status;
    private String moduleId;
    private String period;
    private String keyword;
    /** 只看未关闭（OPEN/ACK/HANDLING） */
    private Boolean onlyOpen;
}
