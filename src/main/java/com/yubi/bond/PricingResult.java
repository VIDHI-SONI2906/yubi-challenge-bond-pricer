package com.yubi.bond;

/** All prices per 100 face. Yield is an annual nominal rate compounded at the bond's frequency. */
public record PricingResult(double cleanPrice, double dirtyPrice, double accruedInterest,
                            double yieldToMaturity, double macaulayDuration, double modifiedDuration,
                            double convexity, double dv01, double yieldElasticity, double marketValue) {
}
