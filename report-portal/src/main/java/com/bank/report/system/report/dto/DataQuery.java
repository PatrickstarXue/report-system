package com.bank.report.system.report.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class DataQuery implements Serializable {
    private static final long serialVersionUID = 1L;

    private String batchId;
    private String modelId;
    private Integer pageNum = 1;
    private Integer pageSize = 20;

    /** 动态查询条件：字段名 -> 值（等值匹配） */
    private Map<String, Object> conditions = new LinkedHashMap<>();
}
