package com.bank.report.system.report.dto;

import lombok.Data;

@Data
public class RecordCountCompareVO {
    private String modelCode;
    private String modelName;
    private String tableName;
    private String periodA;
    private String periodB;
    private long countA;
    private long countB;
    private long diff;
    private String rate;
    private boolean offline;
    private String message;
}
