package com.bank.report.gateway.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 路由表。
 *
 * 设计取舍：路由以「代码 + 环境变量」的方式生成，而不是全部写死在 yml。
 * 原因：开发环境各服务跑在本机不同端口，生产环境走 Nacos 服务发现，
 * 两套地址如果都写在同一个 yml 里，切换 profile 容易漏改。
 * 这里统一用 lb://（服务发现）+ 允许 REPORT_*_URI 覆盖为直连 http://。
 *
 * 阶段说明：P1 阶段只有 report-sys 一个下游服务，其余前缀暂时也指向
 * report-system（单体），保证「网关上线但业务未拆完」期间系统可用。
 * 后续每拆出一个服务，只需改下面一行 uri。
 */
@Configuration
public class GatewayRouteConfig {

    @Bean
    public RouteLocator customRoutes(RouteLocatorBuilder builder, Environment env) {
        // 服务名 + 可覆盖 URI
        String sysUri = env.getProperty("report.route.sys-uri", "lb://report-sys");
        String metaUri = env.getProperty("report.route.meta-uri", "lb://report-meta");
        String dataUri = env.getProperty("report.route.data-uri", "lb://report-data");
        String wfUri = env.getProperty("report.route.wf-uri", "lb://report-wf");
        String portalUri = env.getProperty("report.route.portal-uri", "lb://report-portal");
        String aiUri = env.getProperty("report.route.ai-uri", "lb://report-ai");

        return builder.routes()
                // 认证与系统管理 -> report-sys（已独立部署，端口 8811）
                .route("sys-auth", r -> r.path("/api/auth/**").uri(sysUri))
                .route("sys-core", r -> r.path("/api/system/org/**", "/api/system/user/**",
                        "/api/system/role/**",
                        "/api/system/dict/**", "/api/system/dict-data/**",
                        "/api/system/audit/**").uri(sysUri))
                // 表级权限归属 report-data（唯一实现，其他服务不再暴露同名接口）
                .route("sys-model-perm", r -> r.path("/api/system/model-permission/**")
                        .uri(env.getProperty("report.route.data-uri", "lb://report-data")))
                // 元数据配置
                .route("meta", r -> r.path("/api/meta/**").uri(metaUri))
                // 报送数据 + 重报 + 生成 + 校验 + 调度 + 文件 + 监控预警 + 数据仓库策略
                // 归属 report-data：这些前缀的 Controller/ServiceImpl 只保留一份
                .route("data", r -> r.path("/api/report/**", "/api/validation/**",
                        "/api/schedule/**", "/api/file/**", "/api/monitor/**",
                        "/api/datawarehouse/**", "/api/message/**").uri(dataUri))
                // 审批流归属 report-wf：实例/任务接口只保留一份实现
                .route("wf", r -> r.path("/api/workflow/**").uri(wfUri))
                // 门户与菜单
                .route("portal", r -> r.path("/api/portal/**").uri(portalUri))
                // AI 能力（简报/归因/预审/问答/新规拆解）
                .route("ai", r -> r.path("/api/ai/**").uri(aiUri))
                .build();
    }
}
