package com.bank.report.system.schedule.service.impl;

import com.bank.report.system.schedule.service.JavaJobHandler;
import com.bank.report.system.validation.dto.ValidationRunRequest;
import com.bank.report.system.validation.service.ValidationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JAVA 作业：执行批量全量校验 */
@Component
public class ValidationJavaJobHandler implements JavaJobHandler {

    @Autowired
    private ValidationService validationService;

    @Override
    public String code() {
        return "validation:run";
    }

    @Override
    public String name() {
        return "跑校验（批量全量校验）";
    }

    @Override
    public List<Map<String, String>> paramSchema() {
        List<Map<String, String>> list = new ArrayList<>();
        list.add(param("batchId", "报送批次ID", "是", "待校验的报送批次ID"));
        list.add(param("modelId", "报表模型ID", "否", "留空表示校验该批次模块下全部模型"));
        return list;
    }

    static Map<String, String> param(String name, String desc, String required, String example) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("name", name);
        p.put("desc", desc);
        p.put("required", required);
        p.put("example", example);
        return p;
    }

    @Override
    public void execute(Map<String, Object> params) {
        ValidationRunRequest request = new ValidationRunRequest();
        request.setBatchId(str(params.get("batchId")));
        request.setModelId(str(params.get("modelId")));
        validationService.run(request);
    }

    static String str(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }
}
