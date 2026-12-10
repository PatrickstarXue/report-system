package com.bank.report.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * 模型接入配置。
 *
 * 全部放在 Nacos（report-ai.yml）并用环境变量占位，切换企业模型只改三个值：
 *   report.ai.base-url / report.ai.api-key / report.ai.model
 * 协议固定走 OpenAI 兼容的 /v1/chat/completions，vLLM、Ollama、通义兼容模式、
 * 智谱、DeepSeek 都能直接对接，不需要改代码。
 */
@Data
@ConfigurationProperties(prefix = "report.ai")
public class AiProperties {

    /** 关闭后所有场景直接返回「AI 未启用」，不发起任何外部调用 */
    private boolean enabled = true;

    /** 预留：目前只有 openai-compatible 一种实现 */
    private String provider = "openai-compatible";

    /** 模型服务地址，不带 /v1 后缀，例如 https://api.deepseek.com */
    private String baseUrl = "https://api.deepseek.com";

    /**
     * 对话接口路径。默认 OpenAI 兼容；智谱等把版本段放在 base-url 里的，
     * 只需把这里改成 /chat/completions。
     */
    private String chatPath = "/v1/chat/completions";

    private String apiKey;

    private String model = "deepseek-chat";

    private double temperature = 0.2;

    private int maxTokens = 2000;

    private int timeoutSeconds = 60;

    /** 失败重试次数（不含首次） */
    private int maxRetries = 1;

    /** 公网验证期需要走代理；企业内网把 enabled 置 false 即可 */
    private Proxy proxy = new Proxy();

    private Audit audit = new Audit();

    /** 场景级模型覆盖：scene -> model，为空则用全局 model */
    private Map<String, String> sceneModel = new HashMap<>();

    public String modelOf(String scene) {
        if (scene != null) {
            String m = sceneModel.get(scene);
            if (m != null && !m.trim().isEmpty()) return m.trim();
        }
        return model;
    }

    public boolean configured() {
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    @Data
    public static class Proxy {
        private boolean enabled = false;
        private String host = "127.0.0.1";
        private int port = 7890;
    }

    @Data
    public static class Audit {
        /** 是否保存完整提示词与回复；默认 false，只存摘要（业务数据可能敏感） */
        private boolean storeContent = false;
        /** 摘要截断长度 */
        private int summaryLength = 200;
        private int retentionDays = 90;
    }
}
