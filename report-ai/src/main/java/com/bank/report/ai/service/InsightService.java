package com.bank.report.ai.service;

import com.bank.report.ai.client.ChatResult;

/**
 * AI 场景结果缓存（SYS_AI_INSIGHT）。
 *
 * 同一业务对象（scene + bizId）只保留一条，重复生成时覆盖，
 * 这样页面随时能看上一次的结果，也能对比重新生成后的变化。
 */
public interface InsightService {

    /** 读取缓存；不存在返回 null */
    InsightRecord find(String scene, String bizId);

    /** 覆盖写入 */
    void save(InsightRecord record);

    class InsightRecord {
        public String scene;
        public String bizId;
        public String content;
        public String model;
        public Integer promptTokens;
        public Integer completionTokens;
        public Long latencyMs;
        public String createBy;
        public String createTime;

        public static InsightRecord of(String scene, String bizId, ChatResult result, String createBy) {
            InsightRecord r = new InsightRecord();
            r.scene = scene;
            r.bizId = bizId;
            r.content = result.getContent();
            r.model = result.getModel();
            r.promptTokens = result.getPromptTokens();
            r.completionTokens = result.getCompletionTokens();
            r.latencyMs = result.getLatencyMs();
            r.createBy = createBy;
            return r;
        }
    }
}
