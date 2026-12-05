package com.yubi.bond;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BondPricerTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static Bond bond(double rate, int f, String issue, String mat, DayCount dc) {
        return new Bond("T", 100_000, rate, f, d(issue), d(mat), dc);
    }

    @Test void parAtCouponDateWhenYieldEqualsCoupon() {
        for (int f : new int[]{1, 2, 4, 12}) {
            for (DayCount dc : new DayCount[]{DayCount.THIRTY_360, DayCount.ACT_ACT_ICMA}) {
                Bond b = bond(0.07, f, "2026-03-15", "2036-03-15", dc);
                PricingResult r = BondPricer.priceFromYield(b, d("2026-03-15"), 0.07);
                assertEquals(100.0, r.cleanPrice(), 1e-9, "f=" + f + " dc=" + dc);
                assertEquals(0.0, r.accruedInterest(), 1e-12);
            }
        }
    }

    @Test void matchesTextbookAnnuityFormula() {
        // 10y 8% semi-annual at 6%: 4*(1-1.03^-20)/0.03 + 100*1.03^-20 = 114.8775...
        Bond b = bond(0.08, 2, "2026-06-30", "2036-06-30", DayCount.THIRTY_360);
        double expected = 4 * (1 - Math.pow(1.03, -20)) / 0.03 + 100 * Math.pow(1.03, -20);
        assertEquals(expected, BondPricer.priceFromYield(b, d("2026-06-30"), 0.06).cleanPrice(), 1e-10);
        assertEquals(114.8775, expected, 1e-3);
    }

    @Test void zeroCouponClosedFormAndDuration() {
        Bond b = bond(0.0, 2, "2026-06-30", "2028-06-30", DayCount.ACT_ACT_ICMA);
        PricingResult r = BondPricer.priceFromYield(b, d("2026-06-30"), 0.08);
        assertEquals(100 / Math.pow(1.04, 4), r.cleanPrice(), 1e-10);
        assertEquals(2.0, r.macaulayDuration(), 1e-12, "zero-coupon Macaulay duration equals time to maturity");
    }

    @Test void priceIsStrictlyDecreasingInYield() {
        Bond b = bond(0.065, 2, "2024-02-29", "2039-02-28", DayCount.THIRTY_360);
        double prev = Double.POSITIVE_INFINITY;
        for (double y = -0.02; y <= 0.60; y += 0.005) {
            double p = BondPricer.priceFromYield(b, d("2026-12-04"), y).cleanPrice();
            assertTrue(p < prev, "not decreasing at y=" + y);
            prev = p;
        }
    }

    @Test void accruedInterestBoundsAndDirtyCleanIdentity() {
        Bond b = bond(0.06, 2, "2026-06-30", "2031-06-30", DayCount.THIRTY_360);
        PricingResult r = BondPricer.priceFromYield(b, d("2026-08-30"), 0.05);
        assertEquals(3.0 * 60 / 180, r.accruedInterest(), 1e-12);        // 60 of 180 days
        assertEquals(r.dirtyPrice(), r.cleanPrice() + r.accruedInterest(), 1e-12);
        for (int day = 0; day < 365; day += 7) {
            LocalDate s = d("2026-07-01").plusDays(day);
            PricingResult x = BondPricer.priceFromYield(b, s, 0.05);
            assertTrue(x.accruedInterest() >= 0 && x.accruedInterest() < 3.0 + 1e-12, "accrued out of range on " + s);
        }
    }

    @Test void priceYieldRoundTripAcrossWideGrid() {
        Random rnd = new Random(7);
        int[] freqs = {1, 2, 4, 12};
        for (int i = 0; i < 3000; i++) {
            DayCount dc = DayCount.values()[rnd.nextInt(4)];
            LocalDate settle = d("2026-12-04");
            Bond b = new Bond("R" + i, 1000, rnd.nextInt(1500) / 10_000.0, freqs[rnd.nextInt(4)],
                    settle.minusDays(rnd.nextInt(2000)), settle.plusDays(30 + rnd.nextInt(365 * 30)), dc);
            double y = -0.02 + rnd.nextDouble() * 0.60;
            PricingResult fwd = BondPricer.priceFromYield(b, settle, y);
            if (fwd.cleanPrice() <= 0) continue;
            PricingResult back = BondPricer.priceFromCleanPrice(b, settle, fwd.cleanPrice());
            assertEquals(y, back.yieldToMaturity(), 1e-9, "yield not recovered for " + b);
            assertEquals(fwd.cleanPrice(), back.cleanPrice(), 1e-8);
        }
    }

    @Test void analyticalRiskMeasuresMatchNumericalDerivatives() {
        Bond b = bond(0.075, 2, "2025-05-10", "2035-05-10", DayCount.ACT_ACT_ICMA);
        LocalDate s = d("2026-12-04");
        double y = 0.062;
        PricingResult r = BondPricer.priceFromYield(b, s, y);
        double h = 1e-6;
        double up = BondPricer.priceFromYield(b, s, y + h).dirtyPrice();
        double dn = BondPricer.priceFromYield(b, s, y - h).dirtyPrice();
        assertEquals(-(up - dn) / (2 * h) / r.dirtyPrice(), r.modifiedDuration(), 1e-6);

        double h2 = 1e-4;
        double u2 = BondPricer.priceFromYield(b, s, y + h2).dirtyPrice();
        double d2 = BondPricer.priceFromYield(b, s, y - h2).dirtyPrice();
        double numCvx = (u2 - 2 * r.dirtyPrice() + d2) / (h2 * h2) / r.dirtyPrice();
        assertEquals(numCvx, r.convexity(), 1e-4 * Math.abs(r.convexity()));

        double bpUp = BondPricer.priceFromYield(b, s, y + 1e-4).dirtyPrice();
        double bpDn = BondPricer.priceFromYield(b, s, y - 1e-4).dirtyPrice();
        assertEquals((bpDn - bpUp) / 2, r.dv01(), 1e-7);                  // central difference removes the convexity term
        assertEquals(-r.modifiedDuration() * y, r.yieldElasticity(), 1e-12);
        assertEquals(r.dirtyPrice() / 100.0 * 100_000, r.marketValue(), 1e-6);
    }

    @Test void leapDayMaturityAndOneDayToMaturity() {
        Bond b = bond(0.065, 2, "2023-08-31", "2028-02-29", DayCount.THIRTY_360);
        PricingResult r = BondPricer.priceFromYield(b, d("2028-02-28"), 0.07);
        assertTrue(Double.isFinite(r.cleanPrice()) && r.dirtyPrice() > 100);
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromYield(b, d("2028-02-29"), 0.07));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromYield(b, d("2028-03-01"), 0.07));
    }

    @Test void negativeAndExtremeYieldsStayFiniteAndOrdered() {
        Bond zero = bond(0.0, 1, "2026-12-04", "2031-12-04", DayCount.ACT_365F);
        assertTrue(BondPricer.priceFromYield(zero, d("2026-12-04"), -0.01).cleanPrice() > 100);
        Bond b = bond(0.05, 2, "2026-01-01", "2056-01-01", DayCount.THIRTY_360);
        double p = BondPricer.priceFromYield(b, d("2026-12-04"), 2.0).cleanPrice();
        assertTrue(Double.isFinite(p) && p > 0 && p < 10);
    }

    @Test void solverHandlesNegativeYieldPrices() {
        Bond b = bond(0.005, 1, "2025-01-01", "2030-01-01", DayCount.ACT_365F);
        PricingResult fwd = BondPricer.priceFromYield(b, d("2026-12-04"), -0.0125);
        assertEquals(-0.0125, BondPricer.priceFromCleanPrice(b, d("2026-12-04"), fwd.cleanPrice()).yieldToMaturity(), 1e-10);
    }

    @Test void adversarialInputsAreRejectedNotMispriced() {
        Bond b = bond(0.06, 2, "2026-01-01", "2031-01-01", DayCount.THIRTY_360);
        LocalDate s = d("2026-12-04");
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromYield(b, s, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromYield(b, s, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromYield(b, s, -2.0));   // base would be 0
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromCleanPrice(b, s, 0));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromCleanPrice(b, s, -5));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromCleanPrice(b, s, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromCleanPrice(b, s, 1e12));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromYield(b, d("2025-12-31"), 0.05));
        assertThrows(IllegalArgumentException.class, () -> BondPricer.priceFromYield(b, null, 0.05));
    }

    @Test void identicalInputsGiveBitIdenticalOutputs() {
        Bond b = bond(0.0825, 4, "2024-07-31", "2034-07-31", DayCount.ACT_360);
        PricingResult a = BondPricer.priceFromYield(b, d("2026-12-04"), 0.0777);
        for (int i = 0; i < 100; i++) assertEquals(a, BondPricer.priceFromYield(b, d("2026-12-04"), 0.0777));
    }
}
