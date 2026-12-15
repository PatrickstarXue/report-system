package com.bank.report.system.report.util;

import com.bank.report.common.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** 报送期次 → 数据日期归一化的守卫用例（含闰年/季末/年末边界） */
class ReportPeriodTest {

    @Test
    @DisplayName("6 位期次取月末；闰年 2 月取 29 日")
    void sixDigitToMonthEnd() {
        assertEquals("2024-01-31", ReportPeriod.toDataDate("202401"));
        assertEquals("2024-02-29", ReportPeriod.toDataDate("202402"));
        assertEquals("2023-02-28", ReportPeriod.toDataDate("202302"));
        assertEquals("20240430", ReportPeriod.normalizePeriod("202404"));
    }

    @Test
    @DisplayName("8 位期次与 yyyy-MM-dd 直接归一化")
    void eightDigitAndIso() {
        assertEquals("2024-02-29", ReportPeriod.toDataDate("20240229"));
        assertEquals("2024-02-29", ReportPeriod.toDataDate("2024-02-29"));
        assertEquals("20240229", ReportPeriod.normalizePeriod("2024-02-29"));
    }

    @Test
    @DisplayName("非法期次抛出参数异常")
    void illegalPeriodThrows() {
        assertThrows(BusinessException.class, () -> ReportPeriod.toDataDate(null));
        assertThrows(BusinessException.class, () -> ReportPeriod.toDataDate("2024/02"));
        assertThrows(BusinessException.class, () -> ReportPeriod.toDataDate("202413"));
        assertThrows(BusinessException.class, () -> ReportPeriod.toDataDate("20240230"));
        assertThrows(BusinessException.class, () -> ReportPeriod.toDataDate("123"));
    }

    @Test
    @DisplayName("周期结束日：日报当天/季报季末/年报年末/月报月末")
    void cycleEnd() {
        assertEquals(LocalDate.of(2024, 2, 15), ReportPeriod.cycleEnd("20240215", "DAILY"));
        assertEquals(LocalDate.of(2024, 3, 31), ReportPeriod.cycleEnd("20240215", "QUARTERLY"));
        assertEquals(LocalDate.of(2024, 12, 31), ReportPeriod.cycleEnd("20240215", "YEARLY"));
        assertEquals(LocalDate.of(2024, 2, 29), ReportPeriod.cycleEnd("20240215", "MONTHLY"));
        assertEquals(LocalDate.of(2024, 2, 29), ReportPeriod.cycleEnd("20240215", null));
    }

    @Test
    @DisplayName("周期中文标签")
    void cycleLabel() {
        assertEquals("日报", ReportPeriod.cycleLabel("DAILY"));
        assertEquals("季报", ReportPeriod.cycleLabel("quarterly"));
        assertEquals("年报", ReportPeriod.cycleLabel("YEARLY"));
        assertEquals("月报", ReportPeriod.cycleLabel(null));
    }

    @Test
    @DisplayName("非管理员仅允许周期结束日；管理员放行")
    void assertPeriodAllowed() {
        assertDoesNotThrow(() -> ReportPeriod.assertPeriodAllowed("202402", "MONTHLY", false));
        assertDoesNotThrow(() -> ReportPeriod.assertPeriodAllowed("20240215", "DAILY", false));
        assertThrows(BusinessException.class,
                () -> ReportPeriod.assertPeriodAllowed("20240215", "MONTHLY", false));
        assertDoesNotThrow(() -> ReportPeriod.assertPeriodAllowed("20240215", "MONTHLY", true));
    }
}
