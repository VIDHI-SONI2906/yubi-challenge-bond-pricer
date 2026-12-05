package com.yubi.bond;

import java.time.LocalDate;
import java.util.List;

/**
 * Deterministic bond pricer (street convention, periodic compounding):
 *
 * <pre>
 *   Dirty = sum_j CF_j / (1 + y/f)^(w + j)        j = 0..m-1 remaining coupons
 *   w     = days(settle, nextCoupon) / days(prevCoupon, nextCoupon)
 *   Clean = Dirty - Accrued
 * </pre>
 *
 * Determinism: only IEEE-754 arithmetic and {@link StrictMath#pow} are used, summation order is
 * fixed, and no state is shared between calls, so results are bit-identical across threads,
 * JVMs and platforms.
 */
public final class BondPricer {
    private static final double TOL_REL = 1e-13;
    private static final int MAX_ITER = 200;

    private BondPricer() {}

    /** Cash flows still to be paid at settlement, with discount exponents (in coupon periods). */
    record SettlementCashFlows(double[] cf, double[] exps, double accrued) {}

    static SettlementCashFlows cashFlowsAt(Bond b, LocalDate settle) {
        if (settle == null) throw new IllegalArgumentException("settle date is required");
        if (settle.isBefore(b.issueDate()))
            throw new IllegalArgumentException("settlement " + settle + " is before issue " + b.issueDate());
        if (!settle.isBefore(b.maturityDate()))
            throw new IllegalArgumentException("bond has matured by settlement " + settle);

        List<CouponPeriod> all = CashFlowScheduler.schedule(b);
        int idx = 0;
        while (!settle.isBefore(all.get(idx).payDate())) idx++;   // terminates: settle < maturity

        DayCount dc = b.dayCount();
        CouponPeriod cur = all.get(idx);
        double accrued = cur.coupon()
                * CashFlowScheduler.fraction(dc.days(cur.accrualStart(), settle), dc.days(cur.accrualStart(), cur.payDate()));
        double w = CashFlowScheduler.fraction(dc.days(settle, cur.payDate()), dc.days(cur.refStart(), cur.payDate()));

        int m = all.size() - idx;
        double[] cf = new double[m];
        double[] exps = new double[m];
        for (int j = 0; j < m; j++) {
            cf[j] = all.get(idx + j).cashFlow();
            exps[j] = w + j;
        }
        return new SettlementCashFlows(cf, exps, accrued);
    }

    public static PricingResult priceFromYield(Bond b, LocalDate settle, double y) {
        requireYield(b, y);
        return evaluate(b, cashFlowsAt(b, settle), y);
    }

    public static PricingResult priceFromCleanPrice(Bond b, LocalDate settle, double cleanPrice) {
        if (!Double.isFinite(cleanPrice) || cleanPrice <= 0)
            throw new IllegalArgumentException("clean price must be finite and > 0");
        SettlementCashFlows s = cashFlowsAt(b, settle);
        double y = solveYield(b, s, cleanPrice + s.accrued());
        return evaluate(b, s, y);
    }

    // ---------------------------------------------------------------- internals

    private static void requireYield(Bond b, double y) {
        if (!Double.isFinite(y)) throw new IllegalArgumentException("yield must be finite");
        if (1.0 + y / b.frequency() <= 0)
            throw new IllegalArgumentException("yield must be > -frequency (discount base would be <= 0)");
    }

    private static double dirty(double[] cf, double[] e, int f, double y) {
        double base = 1.0 + y / f;
        double pv = 0;
        for (int j = 0; j < cf.length; j++) {
            if (cf[j] == 0.0) continue;
            pv += cf[j] * StrictMath.pow(base, -e[j]);
        }
        return pv;
    }

    private static double dirtyDerivative(double[] cf, double[] e, int f, double y) {
        double base = 1.0 + y / f;
        double d = 0;
        for (int j = 0; j < cf.length; j++) {
            if (cf[j] == 0.0) continue;
            d -= cf[j] * (e[j] / f) * StrictMath.pow(base, -e[j] - 1.0);
        }
        return d;
    }

    /** Safeguarded Newton-Raphson: Newton steps inside a maintained bisection bracket. */
    private static double solveYield(Bond b, SettlementCashFlows s, double target) {
        int f = b.frequency();
        double[] cf = s.cf();
        double[] e = s.exps();

        double lo = -0.5 * f;
        if (dirty(cf, e, f, lo) < target)
            throw new IllegalArgumentException("price implies a yield below " + (-0.5 * f * 100) + "%");
        double hi = 0.5;
        while (dirty(cf, e, f, hi) > target) {
            hi *= 2;
            if (hi > 1e6) throw new IllegalArgumentException("price implies an unreasonably high yield");
        }

        double guess = b.couponRate() > 0 ? b.couponRate() : 0.05;
        double y = Math.max(lo + 1e-9, Math.min(guess, hi - 1e-9));
        for (int it = 0; it < MAX_ITER; it++) {
            double v = dirty(cf, e, f, y) - target;
            if (Math.abs(v) <= TOL_REL * target) return y;
            if (v > 0) lo = y; else hi = y;
            double next = y - v / dirtyDerivative(cf, e, f, y);
            if (!(next > lo && next < hi)) next = 0.5 * (lo + hi);   // also catches NaN
            if (next == y || hi - lo < 1e-16) return next;
            y = next;
        }
        throw new IllegalStateException("yield solver did not converge");
    }

    private static PricingResult evaluate(Bond b, SettlementCashFlows s, double y) {
        int f = b.frequency();
        double base = 1.0 + y / f;
        double pv = 0, tPv = 0, cvx = 0;
        for (int j = 0; j < s.cf().length; j++) {
            double c = s.cf()[j];
            if (c == 0.0) continue;
            double e = s.exps()[j];
            double term = c * StrictMath.pow(base, -e);
            pv += term;
            tPv += (e / f) * term;
            cvx += e * (e + 1.0) / ((double) f * f) * term / (base * base);
        }
        double accrued = s.accrued();
        double macaulay = tPv / pv;
        double modified = macaulay / base;
        return new PricingResult(
                pv - accrued, pv, accrued, y,
                macaulay, modified, cvx / pv,
                modified * pv * 1e-4,           // price change per +1bp, per 100 face
                -modified * y,                  // (dP/P) / (dy/y)
                pv / 100.0 * b.face());
    }
}
