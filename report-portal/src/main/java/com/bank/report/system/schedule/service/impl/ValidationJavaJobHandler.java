package com.bank.report.system.schedule.service.impl;

import com.bank.report.system.schedule.service.JavaJobHandler;
import com.bank.report.system.validation.dto.ValidationRunRequest;
import com.bank.report.system.validation.service.ValidationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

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
