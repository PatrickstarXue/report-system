package com.bank.report.system.report.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 待办/校验明细中删除单条报表数据
 */
@Data
public class TodoDeleteRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String modelId;
    /** 期次 YYYYMMDD */
    private String period;
    /** 数据行 ID（RPT_*_R 表主键） */
    private String rowId;
}
