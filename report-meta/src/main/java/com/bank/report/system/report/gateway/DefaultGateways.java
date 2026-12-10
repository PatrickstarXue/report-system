package com.bank.report.system.report.gateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 默认空实现，后续模块可直接替换对应 Bean
 * 说明：校验网关已由统一校验引擎（ValidationGatewayImpl）提供实现，不再保留默认放行实现
 */
@Configuration
public class DefaultGateways {

    @Bean
    @ConditionalOnMissingBean(ApprovalGateway.class)
    public ApprovalGateway approvalGateway() {
        return new ApprovalGateway() {
            @Override
            public String start(String batchId, String operatorId, String operatorName) {
                return null;
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(FileGateway.class)
    public FileGateway fileGateway() {
        return (batchId, format) -> null;
    }

    @Bean
    @ConditionalOnMissingBean(NotificationGateway.class)
    public NotificationGateway notificationGateway() {
        return (batchId, event, message) -> { };
    }
}
