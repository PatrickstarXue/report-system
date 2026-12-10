package com.bank.report.data;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 报送数据服务启动入口
 */
@SpringBootApplication
@ComponentScan(basePackages = {"com.bank.report.system", "com.bank.report.common"})
@MapperScan({"com.bank.report.system.mapper", "com.bank.report.system.metadata.mapper", "com.bank.report.system.report.mapper", "com.bank.report.system.workflow.mapper", "com.bank.report.system.portal.mapper", "com.bank.report.system.schedule.mapper", "com.bank.report.system.validation.mapper", "com.bank.report.system.file.mapper", "com.bank.report.system.monitor.mapper"})
@EnableScheduling
@EnableConfigurationProperties
public class DataApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataApplication.class, args);
    }
}
