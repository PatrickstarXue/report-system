package com.bank.report.ai.util;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

/**
 * 报送期次工具。
 *
 * AI 服务只扫描 com.bank.report.ai + com.bank.report.common，
 * 用不到 report-data 里的 ReportPeriod，这里按同一口径独立实现一份，
 * 避免为了一个日期计算把整个业务包拖进来。
 */
public final class PeriodUtil {

    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;

    private PeriodUtil() {
    }

    /** 按报送周期算「当期期次」，8 位 YYYYMMDD：日报当日、月报月末、季报季末、年报年末 */
    public static String currentPeriod(LocalDate date, String reportCycle) {
        String c = reportCycle == null ? "MONTHLY" : reportCycle.trim().toUpperCase();
        LocalDate end;
        if ("DAILY".equals(c)) {
            end = date;
        } else if ("QUARTERLY".equals(c)) {
            int quarter = (date.getMonthValue() - 1) / 3;
            end = YearMonth.of(date.getYear(), quarter * 3 + 3).atEndOfMonth();
        } else if ("YEARLY".equals(c)) {
            end = date.withDayOfYear(date.lengthOfYear());
        } else {
            end = date.withDayOfMonth(date.lengthOfMonth());
        }
        return end.format(BASIC);
    }

    /** 报送周期中文标签 */
    public static String cycleLabel(String reportCycle) {
        String c = reportCycle == null ? "" : reportCycle.trim().toUpperCase();
        if ("DAILY".equals(c)) return "日报";
        if ("QUARTERLY".equals(c)) return "季报";
        if ("YEARLY".equals(c)) return "年报";
        return "月报";
    }

    /** 监管机构中文名 */
    public static String regulatorLabel(String regulator) {
        if (regulator == null || regulator.trim().isEmpty()) return "其他";
        switch (regulator.trim().toUpperCase()) {
            case "NFRA": return "国家金监局";
            case "PBOC": return "中国人民银行";
            case "SAFE": return "国家外汇管理局";
            default: return "系统管理";
        }
    }
}
