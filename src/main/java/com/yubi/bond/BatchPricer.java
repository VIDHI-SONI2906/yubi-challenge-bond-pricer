package com.yubi.bond;

import java.util.List;

/**
 * Prices many bonds. Bonds are independent and the pricer is stateless, so the parallel path
 * is embarrassingly parallel and produces results bit-identical to the sequential path.
 * A failing row yields an error Outcome; it never aborts the batch.
 */
public final class BatchPricer {
    private BatchPricer() {}

    public record Outcome(int line, String id, PricingResult result, String error) {}

    public static Outcome priceOne(CsvIO.Row row) {
        if (row.parseError() != null) return new Outcome(row.line(), row.id(), null, row.parseError());
        PricingRequest r = row.request();
        try {
            PricingResult res = r.mode() == PricingRequest.Mode.YIELD
                    ? BondPricer.priceFromYield(r.bond(), r.settle(), r.value())
                    : BondPricer.priceFromCleanPrice(r.bond(), r.settle(), r.value());
            return new Outcome(row.line(), row.id(), res, null);
        } catch (RuntimeException ex) {
            return new Outcome(row.line(), row.id(), null, ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    public static List<Outcome> priceAll(List<CsvIO.Row> rows, boolean parallel) {
        var stream = parallel ? rows.parallelStream() : rows.stream();
        return stream.map(BatchPricer::priceOne).toList();   // encounter order is preserved
    }
}
