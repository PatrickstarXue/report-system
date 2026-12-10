package com.bank.report.system.validation.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 按「报表 + 期次」批量校验请求（不依赖报送批次） */
@Data
public class PeriodValidationRequest {
    private String period;
    private List<String> modelIds = new ArrayList<>();
}
