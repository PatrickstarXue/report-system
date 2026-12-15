package com.bank.report.common.util;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * 报送期次统一工具。
 *
 * <p>所有服务共用本实现：期次归一、周期结束日、周期标签、当期期次、
 * 监管机构名称。各业务模块保留的同名工具只做委托，不再复制算法。</p>
 */
public final class PeriodUtil {

    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;
    private static final Pattern SAFE = Pattern.compile("^[A-Za-z0-9_-]{1,32}$");
    private static final Pattern DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private PeriodUtil() {}

    /** 无论传入 6 位、8 位还是 yyyy-MM-dd，都归一化为 8 位 YYYYMMDD */
    public static String normalizePeriod(String period) {
        return toDataDate(period).replace("-", "");
    }

    /** 期次转数据日期：6 位 YYYYMM 取月末，8 位 YYYYMMDD 与 yyyy-MM-dd 直接解析 */
    public static String toDataDate(String period) {
        if (period == null || !SAFE.matcher(period).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法的期次: " + period);
        }
        if (DATE.matcher(period).matches()) return period;
        try {
            if (period.length() == 6) {
                return YearMonth.of(Integer.parseInt(period.substring(0, 4)),
                        Integer.parseInt(period.substring(4, 6))).atEndOfMonth().toString();
            }
            if (period.length() == 8) {
                return LocalDate.of(Integer.parseInt(period.substring(0, 4)),
                        Integer.parseInt(period.substring(4, 6)),
                        Integer.parseInt(period.substring(6, 8))).toString();
            }
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "无法解析期次为日期: " + period);
        }
        throw new BusinessException(ResultCode.PARAM_ERROR, "无法解析期次为日期: " + period);
    }

    /** 报送周期中文标签 */
    public static String cycleLabel(String reportCycle) {
        String c = reportCycle == null ? "" : reportCycle.trim().toUpperCase();
        if ("DAILY".equals(c)) return "日报";
        if ("QUARTERLY".equals(c)) return "季报";
        if ("YEARLY".equals(c)) return "年报";
        return "月报";
    }

    /** 报送周期允许选择日期的提示 */
    public static String cycleRule(String reportCycle, boolean admin) {
        String c = reportCycle == null ? "" : reportCycle.trim().toUpperCase();
        if (admin) return "管理员可选任意日期";
        if ("DAILY".equals(c)) return "按日选择";
        if ("QUARTERLY".equals(c)) return "仅可选季末";
        if ("YEARLY".equals(c)) return "仅可选年末";
        return "仅可选月末";
    }

    /** 非管理员只能选择周期结束日：月报月末、季报季末、年报年末；日报任意日期。 */
    public static void assertPeriodAllowed(String period, String reportCycle, boolean admin) {
        if (admin) return;
        String normalized = normalizePeriod(period);
        String allowed = cycleEnd(period, reportCycle).toString().replace("-", "");
        if (!allowed.equals(normalized)) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "非管理员用户只能选择" + cycleLabel(reportCycle) + "的" + cycleEndLabel(reportCycle)
                            + "（" + allowed + "），当前期数 " + normalized + " 不允许提交");
        }
    }

    /** 按期数所在周期给出该周期结束日 */
    public static LocalDate cycleEnd(String period, String reportCycle) {
        LocalDate date = LocalDate.parse(toDataDate(period));
        return cycleEnd(date, reportCycle);
    }

    /** 按日期所在周期给出该周期结束日：日报当日、月报月末、季报季末、年报年末 */
    public static LocalDate cycleEnd(LocalDate date, String reportCycle) {
        String c = reportCycle == null ? "" : reportCycle.trim().toUpperCase();
        if ("DAILY".equals(c)) return date;
        if ("QUARTERLY".equals(c)) {
            int quarter = (date.getMonthValue() - 1) / 3;
            return YearMonth.of(date.getYear(), quarter * 3 + 3).atEndOfMonth();
        }
        if ("YEARLY".equals(c)) return date.withDayOfYear(date.lengthOfYear());
        return date.withDayOfMonth(date.lengthOfMonth());
    }

    /** 按报送周期算「当期期次」，8 位 YYYYMMDD */
    public static String currentPeriod(LocalDate date, String reportCycle) {
        return cycleEnd(date, reportCycle).format(BASIC);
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

    private static String cycleEndLabel(String reportCycle) {
        String c = reportCycle == null ? "" : reportCycle.trim().toUpperCase();
        if ("DAILY".equals(c)) return "任意日期";
        if ("QUARTERLY".equals(c)) return "季末";
        if ("YEARLY".equals(c)) return "年末";
        return "月末";
    }
}
