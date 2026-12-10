package com.bank.report.system.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 双数据源配置：
 * - 达梦（spring.datasource）= 系统库 SYS_*，默认 dataSource / jdbcTemplate（@Primary），MyBatis-Plus 各 Mapper 也走此库。
 * - GBase 8a（report.gbase.datasource）= 业务库 RPT_*，仅 gbaseJdbcTemplate 使用。
 * 一旦自定义 DataSource Bean，Spring Boot 自动配置会整体退场，故两个数据源此处都显式声明。
 */
@Configuration
public class GbaseDataSourceConfig {

    /* ---------------- 达梦系统库（主库） ---------------- */
    @Bean
    @Primary
    @ConfigurationProperties(prefix = "spring.datasource")
    public DataSourceProperties dmDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "dataSource")
    @Primary
    @ConfigurationProperties(prefix = "spring.datasource.hikari")
    public HikariDataSource dmDataSource(@Qualifier("dmDataSourceProperties") DataSourceProperties props) {
        return props.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean(name = "jdbcTemplate")
    @Primary
    public JdbcTemplate jdbcTemplate(@Qualifier("dataSource") DataSource dmDataSource) {
        return new JdbcTemplate(dmDataSource);
    }

    /* ---------------- GBase 8a 业务库 ---------------- */
    @Bean
    @ConfigurationProperties(prefix = "report.gbase.datasource")
    public DataSourceProperties gbaseDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "gbaseDataSource")
    @ConfigurationProperties(prefix = "report.gbase.datasource.hikari")
    public HikariDataSource gbaseDataSource(@Qualifier("gbaseDataSourceProperties") DataSourceProperties props) {
        return props.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean(name = "gbaseJdbcTemplate")
    public JdbcTemplate gbaseJdbcTemplate(@Qualifier("gbaseDataSource") DataSource gbaseDataSource) {
        return new JdbcTemplate(gbaseDataSource);
    }
}
