package com.yubi.bond;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;

/**
 * 60-digit BigDecimal reference used to certify the double-precision hot path.
 * BigDecimal has no fractional power, so this is defined only for settlement on a coupon date
 * (integer discount exponents) - exactly the case where an exact oracle exists.
 */
public final class ReferencePricer {
    private static final MathContext MC = new MathContext(60);

    private ReferencePricer() {}

    public static BigDecimal dirtyPriceOnCouponDate(Bond b, LocalDate settle, double y) {
        BondPricer.SettlementCashFlows s = BondPricer.cashFlowsAt(b, settle);
        for (int j = 0; j < s.exps().length; j++) {
            if (s.exps()[j] != j + 1.0)
                throw new IllegalArgumentException("settlement must fall on a coupon date");
        }
        BigDecimal base = BigDecimal.ONE.add(new BigDecimal(y).divide(BigDecimal.valueOf(b.frequency()), MC), MC);
        BigDecimal sum = BigDecimal.ZERO;
        for (int j = 0; j < s.cf().length; j++) {
            sum = sum.add(new BigDecimal(s.cf()[j]).divide(base.pow(j + 1, MC), MC), MC);
        }
        return sum;
    }
}
