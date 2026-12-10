package com.bank.report.ai.service;

import com.bank.report.ai.client.ChatResult;

import java.util.Map;

/**
 * AI 调用的统一入口：取提示词 → 渲染变量 → 调模型 → 写审计。
 *
 * 各业务场景只调用这里，不直接接触 ChatClient，
 * 这样审计、提示词版本、模型选择对所有场景保持一致。
 */
public interface AiService {

    /** 按场景提示词模板提问，vars 里的值替换模板中的 {{key}} */
    ChatResult ask(String scene, String bizId, Map<String, Object> vars);

    /** 直接给定系统提示词与用户提示词（用于调试或模板不固定的场景） */
    ChatResult askRaw(String scene, String bizId, String systemPrompt, String userPrompt);
}
