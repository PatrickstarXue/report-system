package com.bank.report.system.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.bank.report.common.security.UserContext;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 配置：达梦方言分页 + 公共字段自动填充
 */
@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.DM);
        pagination.setMaxLimit(1000L);
        pagination.setOverflow(false);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    @Bean
    public MetaObjectHandler metaObjectHandler() {
        return new MetaObjectHandler() {
            @Override
            public void insertFill(MetaObject metaObject) {
                String operator = currentOperator();
                LocalDateTime now = LocalDateTime.now();
                fillIfPresent(metaObject, "createBy", operator);
                fillIfPresent(metaObject, "createTime", now);
                fillIfPresent(metaObject, "updateBy", operator);
                fillIfPresent(metaObject, "updateTime", now);
                fillIfPresent(metaObject, "deleted", 0);
            }

            @Override
            public void updateFill(MetaObject metaObject) {
                fillIfPresent(metaObject, "updateBy", currentOperator());
                fillIfPresent(metaObject, "updateTime", LocalDateTime.now());
            }

            private void fillIfPresent(MetaObject metaObject, String field, Object value) {
                if (metaObject.hasSetter(field)) {
                    this.setFieldValByName(field, value, metaObject);
                }
            }

            private String currentOperator() {
                return UserContext.get() == null ? "SYSTEM" : UserContext.get().getUsername();
            }
        };
    }
}
