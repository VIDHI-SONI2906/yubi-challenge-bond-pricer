package com.yubi.bond;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * CSV input/output. Input columns:
 * id,face,couponRatePct,frequency,issueDate,maturityDate,dayCount,settleDate,mode,value
 * where value is a yield in percent (mode=YIELD) or a clean price per 100 (mode=PRICE).
 * A malformed row never aborts the file: it becomes a Row carrying a parse error.
 */
public final class CsvIO {
    private CsvIO() {}

    public record Row(int line, String id, PricingRequest request, String parseError) {}

    public static final String OUT_HEADER =
            "id,status,cleanPrice,dirtyPrice,accrued,yieldPct,macDur,modDur,convexity,dv01,yieldElasticity,marketValue,error";

    public static List<Row> read(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        List<Row> rows = new ArrayList<>();
        boolean headerSkipped = false;
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i).trim();
            if (raw.isEmpty() || raw.startsWith("#")) continue;
            if (!headerSkipped && raw.toLowerCase(Locale.ROOT).startsWith("id,")) {
                headerSkipped = true;
                continue;
            }
            headerSkipped = true;
            rows.add(parseRow(i + 1, raw));
        }
        return rows;
    }

    static Row parseRow(int line, String raw) {
        String[] c = raw.split(",", -1);
        for (int i = 0; i < c.length; i++) c[i] = c[i].trim();
        String id = c.length > 0 ? c[0] : "";
        try {
            if (c.length != 10) throw new IllegalArgumentException("expected 10 columns, got " + c.length);
            Bond bond = new Bond(id,
                    num(c[1], "face"),
                    num(c[2], "couponRatePct") / 100.0,
                    Integer.parseInt(c[3]),
                    LocalDate.parse(c[4]),
                    LocalDate.parse(c[5]),
                    DayCount.parse(c[6]));
            LocalDate settle = LocalDate.parse(c[7]);
            PricingRequest.Mode mode = PricingRequest.Mode.parse(c[8]);
            double v = num(c[9], "value");
            double value = mode == PricingRequest.Mode.YIELD ? v / 100.0 : v;
            return new Row(line, id, new PricingRequest(bond, settle, mode, value), null);
        } catch (RuntimeException ex) {
            return new Row(line, id, null, ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private static double num(String s, String name) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("bad number for " + name + ": '" + s + "'");
        }
    }

    public static void write(Path path, List<BatchPricer.Outcome> outcomes) throws IOException {
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        List<String> out = new ArrayList<>();
        out.add(OUT_HEADER);
        for (BatchPricer.Outcome o : outcomes) {
            if (o.error() != null) {
                out.add(o.id() + ",ERROR,,,,,,,,,,,\"" + o.error().replace("\"", "'") + "\"");
            } else {
                PricingResult r = o.result();
                out.add(String.format(Locale.ROOT, "%s,OK,%.8f,%.8f,%.8f,%.8f,%.8f,%.8f,%.8f,%.8f,%.8f,%.2f,",
                        o.id(), r.cleanPrice(), r.dirtyPrice(), r.accruedInterest(), r.yieldToMaturity() * 100,
                        r.macaulayDuration(), r.modifiedDuration(), r.convexity(), r.dv01(),
                        r.yieldElasticity(), r.marketValue()));
            }
        }
        Files.write(path, out, StandardCharsets.UTF_8);
    }
}
