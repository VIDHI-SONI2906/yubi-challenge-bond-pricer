package com.yubi.bond;

import java.time.LocalDate;

/**
 * One coupon period. {@code refStart} is the (possibly synthetic) regular period start,
 * {@code accrualStart} equals refStart except for a short first-coupon stub where it is the issue date.
 * Amounts are per 100 of face.
 */
public record CouponPeriod(LocalDate refStart, LocalDate accrualStart, LocalDate payDate,
                           double coupon, double principal) {
    public double cashFlow() {
        return coupon + principal;
    }
}
