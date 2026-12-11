package com.bank.report.ai.config;

import com.bank.report.ai.interceptor.AiAuthInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * AI 服务 Web 配置：注册鉴权拦截器，仅放行经网关的请求。
 */
@Configuration
public class AiWebConfig implements WebMvcConfigurer {

    @Autowired
    private AiAuthInterceptor aiAuthInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(aiAuthInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/error");
    }
}
