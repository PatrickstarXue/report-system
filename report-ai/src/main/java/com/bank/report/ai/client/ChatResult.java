package com.bank.report.ai.client;

import lombok.Data;

/** 一次模型调用的结果；失败时 success=false 且带 errorMessage，调用方负责降级 */
@Data
public class ChatResult {

    private boolean success;
    private String content;
    private String model;
    private Integer promptTokens;
    private Integer completionTokens;
    private long latencyMs;
    private String errorMessage;

    public static ChatResult fail(String model, long latencyMs, String errorMessage) {
        ChatResult r = new ChatResult();
        r.setSuccess(false);
        r.setModel(model);
        r.setLatencyMs(latencyMs);
        r.setErrorMessage(errorMessage);
        return r;
    }
}
