package com.bank.report.system.report.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 待办中查看报表数据的查询条件（分页 + 筛选）
 */
@Data
public class ReportTodoQuery implements Serializable {
    private static final long serialVersionUID = 1L;

    private String modelId;
    /** 8 位期次 YYYYMMDD（兼容 6 位） */
    private String period;
    private String instanceId;

    /** 关键字：在所有文本字段中模糊匹配 */
    private String keyword;
    /** 指定筛选列（为空则全列） */
    private String column;

    /** 多字段筛选条件（AND 组合） */
    private List<ReportFilter> filters;

    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
