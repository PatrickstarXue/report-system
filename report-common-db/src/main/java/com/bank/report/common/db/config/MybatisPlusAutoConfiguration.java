package com.bank.report.common.db.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.bank.report.common.security.UserContext;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 公共配置：达梦方言分页 + 公共字段自动填充。
 *
 * 从原来 report-system 的 config/MybatisPlusConfig 提取出来，
 * 微服务后 5 个服务都要这一份，复制 5 遍迟早走样。
 *
 * 前提：所有服务的系统库都是达梦 DM，分页方言固定为 DM。
 * 若某个服务直连 GBase（如 report-data 的业务库），那里需要单独声明分页方言，
 * 不能复用这里的 DbType.DM。
 */
@Configuration
@ConditionalOnClass(MybatisPlusInterceptor.class)
public class MybatisPlusAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "mybatisPlusInterceptor")
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.DM);
        pagination.setMaxLimit(1000L);
        pagination.setOverflow(false);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    @Bean
    @ConditionalOnMissingBean(MetaObjectHandler.class)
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
