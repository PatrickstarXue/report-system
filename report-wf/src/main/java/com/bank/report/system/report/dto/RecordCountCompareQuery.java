package com.bank.report.system.report.dto;

import lombok.Data;

@Data
public class RecordCountCompareQuery {
    private String modelId;
    private String periodA;
    private String periodB;
}
