package com.bank.report.system.validation.dto;

import lombok.Data;

@Data
public class ValidationQuery {

    private String batchId;
    private String moduleId;
    private String modelId;
    private String status;
    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
