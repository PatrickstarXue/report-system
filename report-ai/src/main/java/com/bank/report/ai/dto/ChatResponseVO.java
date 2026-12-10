package com.bank.report.ai.dto;

import lombok.Data;

/** 模型回复 */
@Data
public class ChatResponseVO {

    private boolean success;
    private String content;
    private String model;
    private Long latencyMs;
    private Integer promptTokens;
    private Integer completionTokens;
    private String errorMessage;
}
