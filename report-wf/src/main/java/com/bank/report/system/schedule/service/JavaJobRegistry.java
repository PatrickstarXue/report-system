package com.bank.report.system.schedule.service;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JAVA 作业白名单注册表，禁止反射/任意 URL 调用 */
@Component
public class JavaJobRegistry {

    private final Map<String, JavaJobHandler> handlers = new LinkedHashMap<>();

    @Autowired
    public JavaJobRegistry(List<JavaJobHandler> beans) {
        for (JavaJobHandler bean : beans) {
            handlers.put(bean.code(), bean);
        }
    }

    public boolean exists(String code) {
        return code != null && handlers.containsKey(code.trim());
    }

    public void execute(String code, Map<String, Object> params) throws Exception {
        JavaJobHandler handler = code == null ? null : handlers.get(code.trim());
        if (handler == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "未注册的 JAVA 作业处理器: " + code);
        }
        handler.execute(params == null ? new LinkedHashMap<>() : params);
    }

    public List<Map<String, Object>> options() {
        List<Map<String, Object>> out = new ArrayList<>();
        handlers.forEach((code, handler) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", code);
            item.put("name", handler.name());
            item.put("params", handler.paramSchema());
            out.add(item);
        });
        return out;
    }
}
