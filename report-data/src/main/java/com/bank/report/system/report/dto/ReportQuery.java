package com.bank.report.system.report.dto;

import lombok.Data;

import java.util.List;

@Data
public class ReportQuery {
    private String moduleId;
    private String modelId;
    private String periodStart;
    private String periodEnd;
    private String orgName;
    private String column;
    private String keyword;
    /** 多字段筛选条件（AND 组合） */
    private List<ReportFilter> filters;
    /** 排序列（必须是当前模型启用字段） */
    private String orderField;
    /** 排序方向：ASC / DESC，为空按默认顺序 */
    private String orderDir;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
