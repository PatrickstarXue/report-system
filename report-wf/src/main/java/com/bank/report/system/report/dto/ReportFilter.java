package com.bank.report.system.report.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 报表数据筛选条件：多条件之间按 AND 组合。
 * 字段名必须是当前报表的启用字段，由服务层白名单校验。
 */
@Data
public class ReportFilter implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 字段编码 */
    private String field;
    /** CONTAINS / EQ / NE / GT / GE / LT / LE / EMPTY / NEMPTY */
    private String op;
    /** 比较值，EMPTY / NEMPTY 可为空 */
    private String value;
}
