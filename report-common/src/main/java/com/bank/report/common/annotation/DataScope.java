package com.bank.report.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 数据权限注解（机构维度行级隔离）
 * 标注在 Service 查询方法上，由业务代码结合 UserContext 注入机构过滤条件
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DataScope {

    /** 机构字段名（驼峰），默认 orgId */
    String orgField() default "orgId";

    /** 创建人字段名（驼峰），用于 SELF 范围，默认 createBy */
    String userField() default "createBy";

    /** 是否对超级管理员放开全部数据 */
    boolean superAdminAll() default true;
}
