package com.bank.report.sys;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 系统管理服务。
 *
 * 职责：UAA 认证、机构、用户、角色权限、字典、参数、审计日志。
 *
 * 边界（拆服务时定的，改之前先想清楚）：
 *   属于本服务：sys_* 系统表、登录签发 JWT、权限树、按角色加载权限码
 *   不属于本服务：表级权限 ModelPermissionController（依赖元数据，留给 report-meta）、
 *                门户菜单组装（report-portal）、业务报表（report-data）
 *
 * 注意 componentScan 只扫本包：公共能力（GatewayHeaderAuthFilter、MybatisPlus 配置）
 * 由 report-common-web / report-common-db 的 spring.factories 自动装配，
 * 不需要再扫 com.bank.report.common，否则会与自动配置重复注册 Bean。
 */
@SpringBootApplication
@EnableDiscoveryClient
@MapperScan("com.bank.report.sys.mapper")
@EnableScheduling
@EnableConfigurationProperties
public class SysApplication {
    public static void main(String[] args) {
        SpringApplication.run(SysApplication.class, args);
    }
}
