package com.bank.report.ai.dto;

import lombok.Data;

/** 简报里的单个模块进度，供前端与提示词共用 */
@Data
public class BriefModuleVO {

    private String moduleId;
    private String moduleCode;
    private String moduleName;
    private String regulatorLabel;
    private String cycleLabel;
    private String deadline;
    /** 当期期次 */
    private String period;

    private int modelCount;
    private int completedCount;
    private int operatingCount;
    private int reviewingCount;
    private int failedCount;
    /** 已生成但尚未进入流程（待提交） */
    private int generatedCount;
    private int notStartedCount;

    /** 本期校验未通过条数 */
    private int validationFailedCount;
    /** 当前待办任务数 */
    private int pendingTaskCount;
    /** 已超期待办数 */
    private int overdueTaskCount;

    /** 负责人姓名（逗号分隔） */
    private String owners;
    /** 生成失败原因（取最新一条） */
    private String failureMessage;

    /** COMPLETED / OPERATING / REVIEWING / PARTIAL / FAILED / NOT_STARTED */
    private String status;
    private String statusLabel;
}
