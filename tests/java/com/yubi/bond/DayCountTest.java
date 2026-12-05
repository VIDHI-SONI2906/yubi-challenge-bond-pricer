package com.yubi.bond;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DayCountTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test void thirty360MonthEndRules() {
        assertEquals(60, DayCount.THIRTY_360.days(d("2026-01-31"), d("2026-03-31")));
        assertEquals(60, DayCount.THIRTY_360.days(d("2026-01-30"), d("2026-03-31")));
        assertEquals(62, DayCount.THIRTY_360.days(d("2026-01-29"), d("2026-03-31")));
        assertEquals(180, DayCount.THIRTY_360.days(d("2026-06-30"), d("2026-12-31")));
    }

    @Test void actualCountsHandleLeapYears() {
        assertEquals(2, DayCount.ACT_365F.days(d("2028-02-28"), d("2028-03-01")));
        assertEquals(1, DayCount.ACT_365F.days(d("2027-02-28"), d("2027-03-01")));
        assertEquals(366, DayCount.ACT_360.days(d("2027-12-31"), d("2028-12-31")));
    }

    @Test void regularPeriodFractions() {
        assertEquals(0.5, DayCount.THIRTY_360.regularPeriodFraction(d("2026-01-01"), d("2026-07-01"), 2), 0);
        assertEquals(0.25, DayCount.ACT_ACT_ICMA.regularPeriodFraction(d("2026-01-01"), d("2026-04-01"), 4), 0);
        assertEquals(181 / 365.0, DayCount.ACT_365F.regularPeriodFraction(d("2026-01-01"), d("2026-07-01"), 2), 1e-15);
        assertEquals(181 / 360.0, DayCount.ACT_360.regularPeriodFraction(d("2026-01-01"), d("2026-07-01"), 2), 1e-15);
    }

    @Test void parseAcceptsAliasesAndRejectsGarbage() {
        assertEquals(DayCount.THIRTY_360, DayCount.parse("30/360"));
        assertEquals(DayCount.ACT_365F, DayCount.parse("act/365"));
        assertEquals(DayCount.ACT_ACT_ICMA, DayCount.parse(" ACT/ACT "));
        assertThrows(IllegalArgumentException.class, () -> DayCount.parse("banana"));
    }
}
