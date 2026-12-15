package com.bank.report.system.report.util;

import com.bank.report.common.util.PeriodUtil;

import java.time.LocalDate;

/**
 * 报送期次工具（兼容包装）。
 *
 * <p>算法已统一到 report-common 的 {@link PeriodUtil}，此处保留类名与方法签名，
 * 避免各业务模块大量调用点同时改动。</p>
 */
public final class ReportPeriod {

    private ReportPeriod() {}

    public static String normalizePeriod(String period) {
        return PeriodUtil.normalizePeriod(period);
    }

    public static String toDataDate(String period) {
        return PeriodUtil.toDataDate(period);
    }

    public static String cycleLabel(String reportCycle) {
        return PeriodUtil.cycleLabel(reportCycle);
    }

    public static String cycleRule(String reportCycle, boolean admin) {
        return PeriodUtil.cycleRule(reportCycle, admin);
    }

    public static void assertPeriodAllowed(String period, String reportCycle, boolean admin) {
        PeriodUtil.assertPeriodAllowed(period, reportCycle, admin);
    }

    public static LocalDate cycleEnd(String period, String reportCycle) {
        return PeriodUtil.cycleEnd(period, reportCycle);
    }
}
