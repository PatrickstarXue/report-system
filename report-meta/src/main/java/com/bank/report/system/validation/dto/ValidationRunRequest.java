package com.bank.report.system.validation.dto;

import lombok.Data;

@Data
public class ValidationRunRequest {

    private String batchId;
    /** 为空表示校验该批次模块下全部模型 */
    private String modelId;
}
