package com.bank.report.portal;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * 统一门户服务启动入口
 *
 * 复制双跑：完整镜像 com.bank.report.system，表共用 RSFITOPR。
 * 刻意不启用 @EnableScheduling —— 调度作业归 report-data，避免双跑重复执行。
 */
@SpringBootApplication
@ComponentScan(basePackages = {"com.bank.report.system", "com.bank.report.common"})
@MapperScan({"com.bank.report.system.mapper", "com.bank.report.system.metadata.mapper", "com.bank.report.system.report.mapper", "com.bank.report.system.workflow.mapper", "com.bank.report.system.portal.mapper", "com.bank.report.system.schedule.mapper", "com.bank.report.system.validation.mapper", "com.bank.report.system.file.mapper", "com.bank.report.system.monitor.mapper"})
@EnableConfigurationProperties
public class PortalApplication {

    public static void main(String[] args) {
        SpringApplication.run(PortalApplication.class, args);
    }
}
