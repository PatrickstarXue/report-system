package com.bank.report.system.schedule.service.impl;

import com.bank.report.system.schedule.service.JavaJobHandler;
import com.bank.report.system.validation.dto.PeriodValidationRequest;
import com.bank.report.system.validation.service.ValidationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** JAVA 作业：按报表+期次执行校验 */
@Component
public class ValidationPeriodJavaJobHandler implements JavaJobHandler {

    @Autowired
    private ValidationService validationService;

    @Override
    public String code() {
        return "validation:period";
    }

    @Override
    public String name() {
        return "跑校验（按报表+期次）";
    }

    @Override
    public List<Map<String, String>> paramSchema() {
        List<Map<String, String>> list = new ArrayList<>();
        list.add(ValidationJavaJobHandler.param("period", "报表期次", "是", "如 202610；作为计划作业运行时自动注入运行期次"));
        list.add(ValidationJavaJobHandler.param("modelIds", "报表模型ID", "是", "多个用逗号分隔，如 M01,M02"));
        return list;
    }

    @Override
    public void execute(Map<String, Object> params) {
        PeriodValidationRequest request = new PeriodValidationRequest();
        request.setPeriod(ValidationJavaJobHandler.str(params.get("period")));
        Object models = params.get("modelIds");
        if (models instanceof List) {
            for (Object o : (List<?>) models) {
                if (o != null) request.getModelIds().add(String.valueOf(o));
            }
        } else {
            String s = ValidationJavaJobHandler.str(models);
            if (s != null) {
                List<String> ids = new ArrayList<>();
                for (String part : s.split("[,，\\s]+")) {
                    if (!part.isEmpty()) ids.add(part);
                }
                request.setModelIds(ids);
            }
        }
        validationService.runForPeriods(request);
    }
}
