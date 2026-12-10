package com.bank.report.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.net.InetSocketAddress;
import java.net.Proxy;

/**
 * 模型调用用的 RestTemplate。
 *
 * 单独一个 Bean 而不是复用默认的：超时、代理都按 AI 场景单独设，
 * 避免模型慢响应拖垮其他调用；代理只在验证期开启，企业内网配 false 即可。
 */
@Configuration
public class AiClientConfig {

    @Bean
    public RestTemplate aiRestTemplate(AiProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(1, properties.getTimeoutSeconds()) * 1000;
        factory.setConnectTimeout(Math.min(timeoutMs, 15000));
        factory.setReadTimeout(timeoutMs);
        AiProperties.Proxy p = properties.getProxy();
        if (p != null && p.isEnabled()) {
            factory.setProxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(p.getHost(), p.getPort())));
        }
        return new RestTemplate(factory);
    }
}
