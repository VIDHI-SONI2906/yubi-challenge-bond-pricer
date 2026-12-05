package com.yubi.bond;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Seeded synthetic workload + throughput / latency / correctness measurements. */
public final class Benchmark {
    private Benchmark() {}

    public static final LocalDate SETTLE = LocalDate.of(2026, 12, 4);

    public record Dataset(List<CsvIO.Row> rows, double[] knownYield) {}

    /** Even rows: yield -> price. Odd rows: price (derived from a known yield) -> yield. */
    public static Dataset generate(int n, long seed) {
        Random rnd = new Random(seed);
        int[] freqs = {1, 2, 4, 12};
        DayCount[] dcs = DayCount.values();
        List<CsvIO.Row> rows = new ArrayList<>(n);
        double[] known = new double[n];
        for (int i = 0; i < n; i++) {
            LocalDate maturity = SETTLE.plusYears(1 + rnd.nextInt(30)).plusDays(rnd.nextInt(365));
            LocalDate issue = SETTLE.minusDays(rnd.nextInt(365 * 5));
            Bond b = new Bond("B" + i, 100_000, rnd.nextInt(1201) / 10_000.0, freqs[rnd.nextInt(4)],
                    issue, maturity, dcs[rnd.nextInt(dcs.length)]);
            double y = 0.005 + rnd.nextDouble() * 0.145;
            known[i] = y;
            PricingRequest req = (i % 2 == 0)
                    ? new PricingRequest(b, SETTLE, PricingRequest.Mode.YIELD, y)
                    : new PricingRequest(b, SETTLE, PricingRequest.Mode.PRICE,
                            BondPricer.priceFromYield(b, SETTLE, y).cleanPrice());
            rows.add(new CsvIO.Row(i + 1, b.id(), req, null));
        }
        return new Dataset(rows, known);
    }

    public static void run(int n, long seed) {
        System.out.println("=== Benchmark ===");
        System.out.printf("bonds=%d seed=%d java=%s os=%s cores=%d%n", n, seed,
                System.getProperty("java.version"), System.getProperty("os.name"),
                Runtime.getRuntime().availableProcessors());
        Dataset ds = generate(n, seed);
        List<CsvIO.Row> rows = ds.rows();

        BatchPricer.priceAll(rows.subList(0, Math.min(n, 20_000)), false);   // JIT warm-up
        BatchPricer.priceAll(rows.subList(0, Math.min(n, 20_000)), true);

        // sequential, with per-bond latency capture
        long[] latYield = new long[(n + 1) / 2];
        long[] latPrice = new long[n / 2];
        List<BatchPricer.Outcome> seq = new ArrayList<>(n);
        long t0 = System.nanoTime();
        for (int i = 0; i < n; i++) {
            long s = System.nanoTime();
            seq.add(BatchPricer.priceOne(rows.get(i)));
            long d = System.nanoTime() - s;
            if (i % 2 == 0) latYield[i / 2] = d; else latPrice[i / 2] = d;
        }
        double seqSec = (System.nanoTime() - t0) / 1e9;

        long p0 = System.nanoTime();
        List<BatchPricer.Outcome> par = BatchPricer.priceAll(rows, true);
        double parSec = (System.nanoTime() - p0) / 1e9;

        long errors = seq.stream().filter(o -> o.error() != null).count();
        double maxYieldErr = 0;
        for (int i = 1; i < n; i += 2) {
            BatchPricer.Outcome o = seq.get(i);
            if (o.result() != null)
                maxYieldErr = Math.max(maxYieldErr, Math.abs(o.result().yieldToMaturity() - ds.knownYield()[i]));
        }

        System.out.printf("sequential : %,.0f bonds/s (%.2fs)%n", n / seqSec, seqSec);
        System.out.printf("parallel   : %,.0f bonds/s (%.2fs)  speedup x%.2f%n", n / parSec, parSec, seqSec / parSec);
        System.out.printf("parallel == sequential (bit-identical): %b%n", seq.equals(par));
        System.out.printf("pricing errors: %d | max |recovered yield - true yield|: %.3e%n", errors, maxYieldErr);
        printLatency("yield->price latency", latYield);
        printLatency("price->yield latency", latPrice);
    }

    private static void printLatency(String label, long[] nanos) {
        long[] a = nanos.clone();
        Arrays.sort(a);
        System.out.printf("%s (us): p50=%.2f p95=%.2f p99=%.2f max=%.2f%n", label,
                pct(a, 0.50) / 1e3, pct(a, 0.95) / 1e3, pct(a, 0.99) / 1e3, a[a.length - 1] / 1e3);
    }

    private static double pct(long[] sorted, double p) {
        int idx = (int) Math.ceil(p * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, idx))];
    }
}
