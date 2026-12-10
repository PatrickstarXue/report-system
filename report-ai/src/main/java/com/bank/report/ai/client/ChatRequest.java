package com.bank.report.ai.client;

import lombok.Data;

/** 一次模型调用的请求 */
@Data
public class ChatRequest {

    /** 场景编码，用于选模型、选提示词、写审计，例如 brief / validation / review / qa / change */
    private String scene;

    private String systemPrompt;

    private String userPrompt;

    /** 可选：临时指定模型，为空则按 scene 配置 */
    private String model;

    public static ChatRequest of(String scene, String systemPrompt, String userPrompt) {
        ChatRequest r = new ChatRequest();
        r.setScene(scene);
        r.setSystemPrompt(systemPrompt);
        r.setUserPrompt(userPrompt);
        return r;
    }
}
