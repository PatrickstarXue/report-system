package com.bank.report.ai.client;

import com.bank.report.ai.config.AiProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议实现（/v1/chat/completions）。
 *
 * 覆盖 DeepSeek、通义兼容模式、智谱、vLLM、Ollama 等主流模型服务，
 * 切换模型只改 Nacos 里的 base-url / api-key / model。
 */
@Slf4j
@Component
public class OpenAiCompatibleChatClient implements ChatClient {

    @Autowired private AiProperties properties;
    @Autowired private RestTemplate aiRestTemplate;

    @Override
    public ChatResult chat(ChatRequest request) {
        String model = StringUtils.hasText(request.getModel())
                ? request.getModel().trim()
                : properties.modelOf(request.getScene());
        long start = System.currentTimeMillis();

        if (!properties.isEnabled()) {
            return ChatResult.fail(model, 0, "AI 能力未启用（report.ai.enabled=false）");
        }
        if (!properties.configured()) {
            return ChatResult.fail(model, 0, "未配置模型 API Key（report.ai.api-key）");
        }

        String url = trimSlash(properties.getBaseUrl()) + ensureLeadingSlash(properties.getChatPath());
        int attempts = Math.max(0, properties.getMaxRetries()) + 1;
        String lastError = null;

        for (int i = 0; i < attempts; i++) {
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.setBearerAuth(properties.getApiKey().trim());
                HttpEntity<Map<String, Object>> entity = new HttpEntity<>(buildBody(request, model), headers);

                JsonNode resp = aiRestTemplate.postForObject(url, entity, JsonNode.class);
                ChatResult result = parse(resp, model, System.currentTimeMillis() - start);
                if (result.isSuccess()) return result;
                lastError = result.getErrorMessage();
            } catch (Exception e) {
                lastError = e.getMessage();
                log.warn("模型调用失败 scene={} model={} 第{}次 err={}", request.getScene(), model, i + 1, lastError);
            }
        }
        return ChatResult.fail(model, System.currentTimeMillis() - start,
                "模型调用失败：" + (lastError == null ? "未知错误" : lastError));
    }

    private Map<String, Object> buildBody(ChatRequest request, String model) {
        List<Map<String, String>> messages = new ArrayList<>();
        if (StringUtils.hasText(request.getSystemPrompt())) {
            messages.add(message("system", request.getSystemPrompt()));
        }
        messages.add(message("user", request.getUserPrompt() == null ? "" : request.getUserPrompt()));

        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", properties.getTemperature());
        body.put("max_tokens", properties.getMaxTokens());
        body.put("stream", false);
        return body;
    }

    private Map<String, String> message(String role, String content) {
        Map<String, String> m = new HashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

    private ChatResult parse(JsonNode resp, String model, long latencyMs) {
        if (resp == null) return ChatResult.fail(model, latencyMs, "模型返回为空");
        JsonNode choices = resp.path("choices");
        if (!choices.isArray() || choices.size() == 0) {
            JsonNode err = resp.path("error").path("message");
            return ChatResult.fail(model, latencyMs,
                    err.isTextual() ? err.asText() : "模型未返回 choices");
        }
        String content = choices.get(0).path("message").path("content").asText(null);
        if (!StringUtils.hasText(content)) {
            return ChatResult.fail(model, latencyMs, "模型返回内容为空");
        }
        ChatResult r = new ChatResult();
        r.setSuccess(true);
        r.setContent(content);
        r.setModel(resp.path("model").asText(model));
        JsonNode usage = resp.path("usage");
        if (usage.isObject()) {
            r.setPromptTokens(usage.path("prompt_tokens").asInt(0));
            r.setCompletionTokens(usage.path("completion_tokens").asInt(0));
        }
        r.setLatencyMs(latencyMs);
        return r;
    }

    private String trimSlash(String s) {
        if (s == null) return "";
        String t = s.trim();
        while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
        return t;
    }

    private String ensureLeadingSlash(String s) {
        if (!StringUtils.hasText(s)) return "/v1/chat/completions";
        return s.startsWith("/") ? s : "/" + s;
    }
}
