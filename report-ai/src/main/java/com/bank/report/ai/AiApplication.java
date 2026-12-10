package com.bank.report.ai;

import com.bank.report.ai.config.AiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * AI 能力服务启动入口。
 *
 * 与其他服务不同，这里刻意只扫描 com.bank.report.ai + com.bank.report.common，
 * 不镜像 com.bank.report.system —— AI 服务只做「聚合数据 + 调模型 + 落审计」，
 * 业务写操作一律留给原服务，避免 AI 直接改业务数据。
 */
@SpringBootApplication
@ComponentScan(basePackages = {"com.bank.report.ai", "com.bank.report.common"})
@EnableConfigurationProperties(AiProperties.class)
public class AiApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiApplication.class, args);
    }
}
