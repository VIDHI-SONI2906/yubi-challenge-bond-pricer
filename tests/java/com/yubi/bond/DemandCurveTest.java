package com.yubi.bond;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class DemandCurveTest {
    @Test void fitsElasticityFromTwoObservationsAndRoundTrips() {
        DemandCurve c = DemandCurve.fromObservations(100, 1000, 102, 1000 * Math.pow(1.02, -2.5));
        assertEquals(-2.5, c.elasticity(), 1e-12);
        assertEquals(1000 * Math.pow(1.05, -2.5), c.quantityAt(105), 1e-9);
    }

    @Test void elasticDemandLosesRevenueWhenPriceRises() {
        DemandCurve elastic = new DemandCurve(100, 1000, -2.0);
        DemandCurve inelastic = new DemandCurve(100, 1000, -0.5);
        assertTrue(elastic.isElastic() && !inelastic.isElastic());
        assertTrue(elastic.revenueAt(105) < elastic.revenueAt(100));
        assertTrue(inelastic.revenueAt(105) > inelastic.revenueAt(100));
    }

    @Test void rejectsDegenerateObservations() {
        assertThrows(IllegalArgumentException.class, () -> DemandCurve.fromObservations(100, 10, 100, 12));
        assertThrows(IllegalArgumentException.class, () -> DemandCurve.fromObservations(0, 10, 101, 12));
        assertThrows(IllegalArgumentException.class, () -> new DemandCurve(100, 1000, Double.NaN));
    }
}
