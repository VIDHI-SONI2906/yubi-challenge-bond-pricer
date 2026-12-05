package com.yubi.bond;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Generates the coupon schedule by stepping backwards from maturity.
 * <ul>
 *   <li>Dates are computed from maturity directly (maturity - k*step months), never iteratively,
 *       so month-end clamping (e.g. 31 Aug -> 28 Feb) cannot drift.</li>
 *   <li>End-of-month rule: if maturity is the last day of its month, every coupon date is too.</li>
 *   <li>If the issue date is not a coupon date, the first period is a short stub that accrues
 *       from the issue date and pays a pro-rated coupon.</li>
 *   <li>Payment dates are not business-day adjusted (documented scope limit).</li>
 * </ul>
 */
public final class CashFlowScheduler {
    private CashFlowScheduler() {}

    public static List<CouponPeriod> schedule(Bond bond) {
        int step = 12 / bond.frequency();
        LocalDate maturity = bond.maturityDate();
        boolean eom = maturity.equals(maturity.with(TemporalAdjusters.lastDayOfMonth()));

        List<LocalDate> dates = new ArrayList<>();
        dates.add(maturity);
        LocalDate d = maturity;
        long k = 0;
        while (d.isAfter(bond.issueDate())) {
            k++;
            d = maturity.minusMonths(k * step);
            if (eom) d = d.with(TemporalAdjusters.lastDayOfMonth());
            dates.add(d);
        }
        Collections.reverse(dates);

        DayCount dc = bond.dayCount();
        List<CouponPeriod> periods = new ArrayList<>(dates.size() - 1);
        for (int i = 1; i < dates.size(); i++) {
            LocalDate refStart = dates.get(i - 1);
            LocalDate pay = dates.get(i);
            LocalDate accrualStart = (i == 1 && refStart.isBefore(bond.issueDate())) ? bond.issueDate() : refStart;

            double regular = 100.0 * bond.couponRate() * dc.regularPeriodFraction(refStart, pay, bond.frequency());
            double coupon = regular * fraction(dc.days(accrualStart, pay), dc.days(refStart, pay));
            double principal = (i == dates.size() - 1) ? 100.0 : 0.0;
            periods.add(new CouponPeriod(refStart, accrualStart, pay, coupon, principal));
        }
        return periods;
    }

    static double fraction(long num, long den) {
        return den == 0 ? 0.0 : (double) num / (double) den;
    }
}
