package com.yubi.bond;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * CLI: java -jar bond-pricer.jar --input data/sample_bonds.csv [--output out/results.csv]
 *                                [--benchmark 200000] [--seed 42]
 */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws IOException {
        Path input = null, output = null;
        int benchmark = 0;
        long seed = 42;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--input" -> input = Path.of(args[++i]);
                case "--output" -> output = Path.of(args[++i]);
                case "--benchmark" -> benchmark = Integer.parseInt(args[++i]);
                case "--seed" -> seed = Long.parseLong(args[++i]);
                default -> {
                    System.err.println("unknown argument: " + args[i]);
                    System.err.println("usage: --input file.csv [--output out.csv] [--benchmark N] [--seed S]");
                    System.exit(2);
                }
            }
        }
        if (input == null && benchmark == 0) input = Path.of("data/sample_bonds.csv");

        if (input != null) {
            if (!Files.isRegularFile(input)) {
                System.err.println("input file not found: " + input);
                System.exit(2);
            }
            List<CsvIO.Row> rows = CsvIO.read(input);
            List<BatchPricer.Outcome> outcomes = BatchPricer.priceAll(rows, true);
            printTable(outcomes);
            if (output != null) {
                CsvIO.write(output, outcomes);
                System.out.println("results written to " + output);
            }
        }
        if (benchmark > 0) Benchmark.run(benchmark, seed);
    }

    private static void printTable(List<BatchPricer.Outcome> outcomes) {
        System.out.printf("%-20s %10s %10s %9s %8s %7s %9s %8s%n",
                "id", "clean", "dirty", "accrued", "ytm%", "modDur", "convex", "dv01");
        long ok = 0, bad = 0;
        for (BatchPricer.Outcome o : outcomes) {
            if (o.error() != null) {
                bad++;
                System.out.printf("%-20s ERROR (line %d) %s%n", o.id(), o.line(), o.error());
            } else {
                ok++;
                PricingResult r = o.result();
                System.out.printf("%-20s %10.4f %10.4f %9.4f %8.4f %7.3f %9.3f %8.5f%n", o.id(),
                        r.cleanPrice(), r.dirtyPrice(), r.accruedInterest(), r.yieldToMaturity() * 100,
                        r.modifiedDuration(), r.convexity(), r.dv01());
            }
        }
        System.out.printf("%n%d priced, %d rejected%n%n", ok, bad);
    }
}
