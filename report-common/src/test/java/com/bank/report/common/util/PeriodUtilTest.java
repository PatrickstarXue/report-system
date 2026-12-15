package com.bank.report.common.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PeriodUtilTest {

    @Test
    void normalizeSixDigitToMonthEnd() {
        assertEquals("20260228", PeriodUtil.normalizePeriod("202602"));
    }

    @Test
    void normalizeLeapYearMonthToMonthEnd() {
        assertEquals("20240229", PeriodUtil.normalizePeriod("202402"));
    }

    @Test
    void normalizeEightDigitAndDashDate() {
        assertEquals("20260315", PeriodUtil.normalizePeriod("20260315"));
        assertEquals("20260315", PeriodUtil.normalizePeriod("2026-03-15"));
    }

    @Test
    void cycleEndQuarterAndYear() {
        assertEquals("20260331", PeriodUtil.cycleEnd("20260210", "QUARTERLY").toString().replace("-", ""));
        assertEquals("20261231", PeriodUtil.cycleEnd("20260310", "YEARLY").toString().replace("-", ""));
        assertEquals("20260331", PeriodUtil.cycleEnd("20260310", "MONTHLY").toString().replace("-", ""));
    }

    @Test
    void currentPeriodUsesSameRuleAcrossServices() {
        LocalDate date = LocalDate.of(2026, 3, 15);
        assertEquals("20260315", PeriodUtil.currentPeriod(date, "DAILY"));
        assertEquals("20260331", PeriodUtil.currentPeriod(date, "MONTHLY"));
        assertEquals("20260331", PeriodUtil.currentPeriod(date, "QUARTERLY"));
        assertEquals("20261231", PeriodUtil.currentPeriod(date, "YEARLY"));
    }

    @Test
    void labelsAreStable() {
        assertEquals("日报", PeriodUtil.cycleLabel("DAILY"));
        assertEquals("季报", PeriodUtil.cycleLabel("QUARTERLY"));
        assertEquals("年报", PeriodUtil.cycleLabel("YEARLY"));
        assertEquals("月报", PeriodUtil.cycleLabel("anything"));
        assertEquals("国家金监局", PeriodUtil.regulatorLabel("nfra"));
        assertEquals("其他", PeriodUtil.regulatorLabel(null));
    }

    @Test
    void rejectInvalidPeriod() {
        assertThrows(RuntimeException.class, () -> PeriodUtil.normalizePeriod("202613"));
        assertThrows(RuntimeException.class, () -> PeriodUtil.normalizePeriod("../etc/passwd"));
    }
}
