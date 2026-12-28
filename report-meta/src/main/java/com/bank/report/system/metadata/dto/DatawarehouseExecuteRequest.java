package com.bank.report.system.metadata.dto;

import lombok.Data;

@Data
public class DatawarehouseExecuteRequest {
    /** 已保存的策略 ID：执行仅接受预注册策略，不再接受请求内直传 SQL */
    private String strategyId;
    private String dbType;
    private String sqlType;
    private String sqlText;
    private String params;
}
