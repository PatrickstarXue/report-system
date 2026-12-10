package com.bank.report.system.report.dto;

import lombok.Data;

import java.util.List;

/** 报表生成请求 */
@Data
public class ReportGenerateRunRequest {
    private String moduleId;
    private String period;
    private List<String> modelIds;
    /** 当期已有数据时是否确认覆盖 */
    private boolean confirm;
    /** 是否在生成成功后创建待办任务 */
    private boolean createTodo;
}
