package com.bank.report.system.report.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/** 待办报表数据新增单条记录：按模型 + 期次写入 _R 表 */
@Data
public class TodoAddRequest {
    private String modelId;
    private String period;
    /** 业务字段值，键为字段编码 */
    private Map<String, Object> row = new LinkedHashMap<>();
}
