package com.bank.report.ai.audit;

import lombok.Data;

/** 一次模型调用的审计记录 */
@Data
public class AuditRecord {

    private String scene;
    private String bizId;
    private String userId;
    private String userName;
    private String model;
    private Integer promptTokens;
    private Integer completionTokens;
    private long latencyMs;
    /** SUCCESS / FAILED */
    private String status;
    private String errorMessage;
    /** 请求摘要（默认截断；report.ai.audit.store-content=true 时存全文） */
    private String requestSummary;
    private String responseSummary;
}
