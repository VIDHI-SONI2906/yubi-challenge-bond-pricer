package com.yubi.bond;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BatchPricerTest {

    @Test void parallelResultsAreBitIdenticalToSequential() {
        Benchmark.Dataset ds = Benchmark.generate(5000, 123);
        List<BatchPricer.Outcome> seq = BatchPricer.priceAll(ds.rows(), false);
        List<BatchPricer.Outcome> par = BatchPricer.priceAll(ds.rows(), true);
        assertEquals(seq, par);
        assertTrue(seq.stream().allMatch(o -> o.error() == null), "synthetic workload must price cleanly");
    }

    @Test void priceRowsRecoverTheirKnownYield() {
        Benchmark.Dataset ds = Benchmark.generate(2000, 5);
        List<BatchPricer.Outcome> out = BatchPricer.priceAll(ds.rows(), true);
        for (int i = 1; i < out.size(); i += 2)
            assertEquals(ds.knownYield()[i], out.get(i).result().yieldToMaturity(), 1e-9);
    }

    @Test void oneBadRowNeverAbortsTheBatch(@TempDir Path tmp) throws IOException {
        Path in = tmp.resolve("in.csv");
        Files.writeString(in, String.join("\n",
                "id,face,couponRatePct,frequency,issueDate,maturityDate,dayCount,settleDate,mode,value",
                "GOOD1,100000,7.0,2,2025-01-01,2030-01-01,THIRTY_360,2026-12-04,YIELD,7.0",
                "BAD-NUM,100000,abc,2,2025-01-01,2030-01-01,THIRTY_360,2026-12-04,YIELD,7.0",
                "BAD-MODE,100000,7.0,2,2025-01-01,2030-01-01,THIRTY_360,2026-12-04,SELL,7.0",
                "BAD-DC,100000,7.0,2,2025-01-01,2030-01-01,WEEKLY,2026-12-04,YIELD,7.0",
                "BAD-NAN,100000,7.0,2,2025-01-01,2030-01-01,THIRTY_360,2026-12-04,YIELD,NaN",
                "",
                "# a comment",
                "GOOD2,100000,7.0,2,2025-01-01,2030-01-01,ACT_365F,2026-12-04,PRICE,99.0"));
        List<BatchPricer.Outcome> out = BatchPricer.priceAll(CsvIO.read(in), true);
        assertEquals(6, out.size());
        assertNull(out.get(0).error());
        for (int i = 1; i <= 4; i++) assertNotNull(out.get(i).error(), out.get(i).id());
        assertNull(out.get(5).error());
        assertEquals(99.0, out.get(5).result().cleanPrice(), 1e-8);
        assertEquals(2, out.get(1).line() - 1, "line numbers refer to the source file");
    }

    @Test void outputCsvRoundTripsStatusAndErrors(@TempDir Path tmp) throws IOException {
        Path in = tmp.resolve("in.csv");
        Files.writeString(in, String.join("\n",
                "id,face,couponRatePct,frequency,issueDate,maturityDate,dayCount,settleDate,mode,value",
                "OK1,100000,7.0,2,2025-01-01,2030-01-01,THIRTY_360,2026-12-04,YIELD,7.0",
                "BAD1,100000,7.0,5,2025-01-01,2030-01-01,THIRTY_360,2026-12-04,YIELD,7.0"));
        Path out = tmp.resolve("o/out.csv");
        CsvIO.write(out, BatchPricer.priceAll(CsvIO.read(in), false));
        List<String> lines = Files.readAllLines(out);
        assertEquals(CsvIO.OUT_HEADER, lines.get(0));
        assertTrue(lines.get(1).startsWith("OK1,OK,"));
        assertTrue(lines.get(2).startsWith("BAD1,ERROR,"));
    }
}
