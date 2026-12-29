package com.bank.report.system.schedule.service;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** JAVA 类型作业处理器（仅白名单注册的实现可被调度执行） */
public interface JavaJobHandler {

    String code();

    String name();

    void execute(Map<String, Object> params) throws Exception;

    /** 参数模板：[{name, desc, required, example}]，供前端新建作业时带出 */
    default List<Map<String, String>> paramSchema() {
        return Collections.emptyList();
    }
}
