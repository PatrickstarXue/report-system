package com.bank.report.sys.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 审计日志查询条件
 */
@Data
public class AuditLogQuery implements Serializable {

    private static final long serialVersionUID = 1L;

    private String module;
    private String username;
    private String type;

    /** yyyy-MM-dd HH:mm:ss */
    private String startTime;

    /** yyyy-MM-dd HH:mm:ss */
    private String endTime;

    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
