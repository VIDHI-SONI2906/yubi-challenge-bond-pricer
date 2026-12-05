package com.yubi.bond;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CashFlowSchedulerTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static Bond bond(double rate, int f, String issue, String mat, DayCount dc) {
        return new Bond("T", 100, rate, f, d(issue), d(mat), dc);
    }

    @Test void regularScheduleInvariants() {
        List<CouponPeriod> p = CashFlowScheduler.schedule(bond(0.06, 2, "2026-01-15", "2031-01-15", DayCount.THIRTY_360));
        assertEquals(10, p.size());
        assertEquals(d("2031-01-15"), p.get(9).payDate());
        double principal = 0;
        for (int i = 0; i < p.size(); i++) {
            assertEquals(3.0, p.get(i).coupon(), 1e-12);
            principal += p.get(i).principal();
            if (i > 0) assertTrue(p.get(i).payDate().isAfter(p.get(i - 1).payDate()), "dates strictly increase");
            if (i > 0) assertEquals(p.get(i - 1).payDate(), p.get(i).refStart(), "periods are contiguous");
        }
        assertEquals(100.0, principal, 0, "principal is repaid exactly once");
        assertEquals(p.get(0).refStart(), p.get(0).accrualStart(), "no stub when issue is a coupon date");
    }

    @Test void endOfMonthRuleFollowsLeapDayMaturity() {
        List<CouponPeriod> p = CashFlowScheduler.schedule(bond(0.06, 2, "2026-08-31", "2028-02-29", DayCount.THIRTY_360));
        List<LocalDate> pay = p.stream().map(CouponPeriod::payDate).toList();
        assertEquals(List.of(d("2027-02-28"), d("2027-08-31"), d("2028-02-29")), pay);
    }

    @Test void nonEndOfMonthDatesDoNotDrift() {
        List<CouponPeriod> p = CashFlowScheduler.schedule(bond(0.06, 2, "2029-08-30", "2030-08-30", DayCount.THIRTY_360));
        List<LocalDate> pay = p.stream().map(CouponPeriod::payDate).toList();
        assertEquals(List.of(d("2030-02-28"), d("2030-08-30")), pay);   // Feb clamped, Aug back to the 30th
    }

    @Test void shortFirstCouponStubIsProRated() {
        List<CouponPeriod> p = CashFlowScheduler.schedule(bond(0.06, 2, "2026-10-15", "2031-06-30", DayCount.THIRTY_360));
        CouponPeriod first = p.get(0);
        assertEquals(d("2026-06-30"), first.refStart());
        assertEquals(d("2026-10-15"), first.accrualStart());
        assertEquals(d("2026-12-31"), first.payDate());
        // 30/360 US: Oct 15 -> Dec 31 keeps day 31 (start day is not 30/31) = 30*2 + 16 = 76 days of 180
        assertEquals(76L, DayCount.THIRTY_360.days(d("2026-10-15"), d("2026-12-31")));
        assertEquals(3.0 * 76 / 180, first.coupon(), 1e-12);
    }

    @Test void actualConventionsGiveVaryingCoupons() {
        List<CouponPeriod> p = CashFlowScheduler.schedule(bond(0.073, 2, "2026-01-01", "2027-01-01", DayCount.ACT_365F));
        assertEquals(100 * 0.073 * 181 / 365.0, p.get(0).coupon(), 1e-12);
        assertEquals(100 * 0.073 * 184 / 365.0, p.get(1).coupon(), 1e-12);
    }

    @Test void periodCountsForAllFrequencies() {
        assertEquals(5, CashFlowScheduler.schedule(bond(0.05, 1, "2026-01-01", "2031-01-01", DayCount.THIRTY_360)).size());
        assertEquals(20, CashFlowScheduler.schedule(bond(0.05, 4, "2026-01-01", "2031-01-01", DayCount.THIRTY_360)).size());
        assertEquals(60, CashFlowScheduler.schedule(bond(0.05, 12, "2026-01-01", "2031-01-01", DayCount.THIRTY_360)).size());
    }

    @Test void invalidTermSheetsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> bond(0.05, 3, "2026-01-01", "2031-01-01", DayCount.THIRTY_360));
        assertThrows(IllegalArgumentException.class, () -> bond(-0.01, 2, "2026-01-01", "2031-01-01", DayCount.THIRTY_360));
        assertThrows(IllegalArgumentException.class, () -> bond(0.05, 2, "2031-01-01", "2026-01-01", DayCount.THIRTY_360));
        assertThrows(IllegalArgumentException.class, () -> bond(Double.NaN, 2, "2026-01-01", "2031-01-01", DayCount.THIRTY_360));
    }
}
