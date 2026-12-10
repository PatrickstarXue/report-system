package com.bank.report.ai.client;

/**
 * 模型调用抽象。
 *
 * 业务场景只依赖这个接口，不直接接触 HTTP 与协议细节，
 * 将来要换非 OpenAI 兼容的私有协议时只新增一个实现类即可。
 */
public interface ChatClient {

    ChatResult chat(ChatRequest request);
}
