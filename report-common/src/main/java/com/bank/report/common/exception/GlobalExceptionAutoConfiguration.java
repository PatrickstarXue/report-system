package com.bank.report.common.exception;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 各服务只扫描自身包，全局异常处理需通过自动装配注册；网关是响应式应用，无 servlet API 时跳过 */
@Configuration
@ConditionalOnClass(name = "javax.servlet.ServletException")
public class GlobalExceptionAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(GlobalExceptionHandler.class)
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}
