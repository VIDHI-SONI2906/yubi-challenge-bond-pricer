package com.yubi.bond;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Day-count conventions. Each convention answers two questions:
 * <ol>
 *   <li>{@link #days}: the day-count numerator between two dates (used for accrual proration).</li>
 *   <li>{@link #regularPeriodFraction}: the year fraction of one full regular coupon period
 *       (used to size the coupon).</li>
 * </ol>
 * 30/360 is the US bond-basis variant (no February end-of-month adjustment; see SUBMISSION.md).
 */
public enum DayCount {
    THIRTY_360,
    ACT_360,
    ACT_365F,
    ACT_ACT_ICMA;

    public long days(LocalDate a, LocalDate b) {
        if (this == THIRTY_360) {
            int d1 = a.getDayOfMonth();
            int d2 = b.getDayOfMonth();
            if (d1 == 31) d1 = 30;
            if (d2 == 31 && d1 == 30) d2 = 30;
            return 360L * (b.getYear() - a.getYear())
                    + 30L * (b.getMonthValue() - a.getMonthValue())
                    + (d2 - d1);
        }
        return ChronoUnit.DAYS.between(a, b);
    }

    /** Year fraction covered by one full coupon period [start, end] at the given frequency. */
    public double regularPeriodFraction(LocalDate start, LocalDate end, int frequency) {
        return switch (this) {
            case THIRTY_360, ACT_ACT_ICMA -> 1.0 / frequency;
            case ACT_360 -> ChronoUnit.DAYS.between(start, end) / 360.0;
            case ACT_365F -> ChronoUnit.DAYS.between(start, end) / 365.0;
        };
    }

    public static DayCount parse(String s) {
        String k = s.trim().toUpperCase().replace('/', '_').replace("-", "_");
        return switch (k) {
            case "THIRTY_360", "30_360", "30E_360" -> THIRTY_360;
            case "ACT_360" -> ACT_360;
            case "ACT_365F", "ACT_365", "ACT_365_FIXED" -> ACT_365F;
            case "ACT_ACT_ICMA", "ACT_ACT" -> ACT_ACT_ICMA;
            default -> throw new IllegalArgumentException("unknown day count: " + s);
        };
    }
}
