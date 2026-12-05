package com.yubi.bond;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Certifies the double hot path against a 60-digit BigDecimal oracle. */
class ReferencePricerParityTest {
    @Test void doublePathMatchesBigDecimalOnCouponDates() {
        Random rnd = new Random(11);
        int[] freqs = {1, 2, 4, 12};
        double worst = 0;
        for (int i = 0; i < 2000; i++) {
            int f = freqs[rnd.nextInt(4)];
            LocalDate settle = LocalDate.of(2026, 1, 1).plusMonths(rnd.nextInt(36));
            Bond b = new Bond("P" + i, 1000, rnd.nextInt(1500) / 10_000.0, f,
                    settle, settle.plusYears(1 + rnd.nextInt(30)),
                    rnd.nextBoolean() ? DayCount.THIRTY_360 : DayCount.ACT_ACT_ICMA);
            double y = -0.01 + rnd.nextDouble() * 0.30;
            double fast = BondPricer.priceFromYield(b, settle, y).dirtyPrice();
            double exact = ReferencePricer.dirtyPriceOnCouponDate(b, settle, y).doubleValue();
            worst = Math.max(worst, Math.abs(fast - exact));
            assertEquals(exact, fast, 1e-9, "parity broken for " + b);
        }
        assertTrue(worst < 1e-9);
    }

    @Test void referenceRefusesMidPeriodSettlement() {
        Bond b = new Bond("X", 100, 0.06, 2, LocalDate.of(2026, 1, 1), LocalDate.of(2030, 1, 1), DayCount.THIRTY_360);
        assertThrows(IllegalArgumentException.class,
                () -> ReferencePricer.dirtyPriceOnCouponDate(b, LocalDate.of(2026, 3, 15), 0.05));
    }
}
