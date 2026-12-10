package com.bank.report.system.validation.gateway;

import com.bank.report.system.report.gateway.ValidationGateway;
import com.bank.report.system.validation.service.ValidationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 统一校验引擎网关实现：批次提交时由校验引擎接管，阻断错误级问题
 */
@Component
public class ValidationGatewayImpl implements ValidationGateway {

    @Autowired
    private ValidationService validationService;

    @Override
    public List<ValidationIssue> validate(String batchId, String modelId) {
        return validationService.validateForSubmit(batchId, modelId);
    }
}
