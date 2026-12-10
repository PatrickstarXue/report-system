package com.bank.report.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作审计注解，被标注的方法调用后写入审计日志
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditLog {

    /** 模块名称 */
    String module() default "";

    /** 操作描述 */
    String operation() default "";

    /** 操作类型：INSERT/UPDATE/DELETE/QUERY/LOGIN/OTHER */
    String type() default "OTHER";

    /** 是否记录请求参数（敏感参数需自行脱敏） */
    boolean recordParams() default false;
}
