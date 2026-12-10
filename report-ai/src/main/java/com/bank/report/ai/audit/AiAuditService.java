package com.bank.report.ai.audit;

/** 模型调用审计：谁、什么场景、用了哪个模型、耗时与 token、结果如何 */
public interface AiAuditService {

    void record(AuditRecord record);
}
