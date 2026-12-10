package com.bank.report.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 统一网关。
 *
 * 职责边界（重要，避免后来者往这里塞业务逻辑）：
 *   做：路由转发、JWT 验签、用户上下文透传到下游请求头、跨域、限流、日志。
 *   不做：不查数据库、不做权限判定（除"是否登录"）、不做业务校验。
 *
 * 权限判定放在各服务 @RequirePermission + AOP，因为只有服务自己知道
 * 该接口对应哪张表、需要哪个动作的授权，网关不具备这个知识。
 */
@SpringBootApplication
@EnableDiscoveryClient
public class GatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
