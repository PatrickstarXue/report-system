package com.bank.report.system.validation.dto;

import lombok.Data;

@Data
public class RealtimeRequest {

    private String batchId;
    private String modelId;
    private String dataId;
}
