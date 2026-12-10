package com.bank.report.system.metadata.dto;

import lombok.Data;

@Data
public class DatawarehouseExecuteRequest {
    private String dbType;
    private String sqlType;
    private String sqlText;
    private String params;
}
