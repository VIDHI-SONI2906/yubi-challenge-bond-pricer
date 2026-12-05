package com.yubi.bond;

/**
 * Constant-elasticity demand: Q(P) = Q0 * (P / P0)^elasticity, elasticity &lt; 0.
 * Used for the "price elasticity of demand" requirement: given two observed (price, quantity)
 * points from an order book or auction, fit the elasticity and extrapolate demand and revenue.
 */
public record DemandCurve(double basePrice, double baseQuantity, double elasticity) {

    public DemandCurve {
        if (!(basePrice > 0) || !(baseQuantity > 0) || !Double.isFinite(elasticity))
            throw new IllegalArgumentException("basePrice and baseQuantity must be > 0, elasticity finite");
    }

    public static DemandCurve fromObservations(double p1, double q1, double p2, double q2) {
        if (!(p1 > 0 && p2 > 0 && q1 > 0 && q2 > 0) || p1 == p2)
            throw new IllegalArgumentException("need two distinct positive (price, quantity) observations");
        double e = Math.log(q2 / q1) / Math.log(p2 / p1);
        return new DemandCurve(p1, q1, e);
    }

    public double quantityAt(double price) {
        if (!(price > 0)) throw new IllegalArgumentException("price must be > 0");
        return baseQuantity * Math.pow(price / basePrice, elasticity);
    }

    public double revenueAt(double price) {
        return price * quantityAt(price);
    }

    /** Elastic demand (|e| &gt; 1): raising price lowers revenue. */
    public boolean isElastic() {
        return Math.abs(elasticity) > 1.0;
    }
}
