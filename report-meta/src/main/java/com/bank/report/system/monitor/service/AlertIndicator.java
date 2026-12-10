package com.bank.report.system.monitor.service;

/** 预警指标枚举：编码与 SYS_ALERT_RULE.INDICATOR 一一对应 */
public enum AlertIndicator {

    OVERDUE("应报未报"),
    REPORT_FAILED("报表生成失败"),
    VALIDATION_FAILED("校验不通过"),
    JOB_FAILED("调度作业失败"),
    TODO_OVERDUE("待办超时");

    private final String defaultName;

    AlertIndicator(String defaultName) {
        this.defaultName = defaultName;
    }

    public String getDefaultName() {
        return defaultName;
    }

    public static AlertIndicator of(String code) {
        if (code == null) return null;
        for (AlertIndicator v : values()) {
            if (v.name().equalsIgnoreCase(code.trim())) return v;
        }
        return null;
    }
}
