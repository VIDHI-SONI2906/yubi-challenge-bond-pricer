# Yubi Challenge - Problem 1: High-Precision Bond Pricing Engine (Java)

Deterministic bond pricer: term-sheet conventions, day counts, cash-flow schedules, yield <-> price
solving, risk measures (duration, convexity, DV01), price elasticity, and a parallel batch engine.

**Candidate:** Vidhi Soni, VIT Bhopal University

## Run (one command)

```bash
make run
```

Builds the Docker image (compiles and runs all 32 tests), then prices `data/sample_bonds.csv`
and runs a 200,000-bond benchmark. Expected wall time is under 3 minutes (the first build also
downloads Maven dependencies).

Without `make`:

```bash
docker build -t yubi-bond-pricer .
docker run --rm yubi-bond-pricer
```

## Run without Docker

Requires JDK 21 or newer (built for Java 21, also tested on Java 23) and Maven 3.9+.

```bash
mvn -B test
mvn -B -DskipTests package
java -jar target/bond-pricer.jar --input data/sample_bonds.csv --output out/results.csv --benchmark 200000
```

On Windows use `target\bond-pricer.jar`, `data\sample_bonds.csv` and `out\results.csv`.
`make test` and `make local` run the same steps.

Expected output: a table of 14 priced bonds and 5 rows marked `ERROR` (deliberately bad rows in the
sample file), `14 priced, 5 rejected`, then benchmark lines ending with
`parallel == sequential (bit-identical): true`.

## What it does

| Input | Output |
|---|---|
| Yield (`mode=YIELD`) | clean/dirty price, accrued, duration, convexity, DV01, elasticity, market value |
| Clean price (`mode=PRICE`) | the same, plus the solved yield |

CSV columns: `id,face,couponRatePct,frequency,issueDate,maturityDate,dayCount,settleDate,mode,value`
(`value` = yield in % or clean price per 100). Day counts: `THIRTY_360`, `ACT_360`, `ACT_365F`, `ACT_ACT_ICMA`.
Bad rows are reported per row with a reason; they never abort the batch.

CLI: `java -jar bond-pricer.jar --input f.csv [--output out.csv] [--benchmark N] [--seed S]`

## Architecture

```
CsvIO -> Row -> BatchPricer (parallel stream, stateless)
                    |
                    v
  BondPricer.priceFromYield / priceFromCleanPrice
        |                         |
  CashFlowScheduler          safeguarded Newton + bisection
  (backward from maturity,   (yield solver)
   EOM rule, stub period)
        |
  DayCount (30/360, ACT/360, ACT/365F, ACT/ACT ICMA)

ReferencePricer (BigDecimal, 60 digits)  -> test oracle for the double hot path
DemandCurve (constant elasticity)         -> price elasticity of demand
```

Formula: `Dirty = sum CF_j / (1 + y/f)^(w + j)`, `w = days(settle,next)/days(prev,next)`, `Clean = Dirty - Accrued`.

## Tests (32)

Unit, edge-case and invariant tests, run with `mvn -B test`:
- price strictly decreasing in yield; par at coupon date when yield equals coupon
- price -> yield -> price round-trip (3,000 random bonds)
- analytical duration, convexity and DV01 match numerical derivatives
- double-precision path matches a 60-digit BigDecimal oracle
- parallel batch output is bit-identical to sequential
- leap-day maturity, month-end rule, short first coupon, matured bonds, NaN/Infinity, malformed CSV rows

## Benchmark (200,000 bonds, seed 42)

Windows 11, 16 cores, Java 23: ~14,400 bonds/s sequential, ~150,200 bonds/s parallel (x10.5).
Latency p50/p99: 7.7 / 70 us (yield -> price), 61 / 722 us (price -> yield).

## Layout

```
src/main/java/com/yubi/bond/   engine
tests/java/com/yubi/bond/      unit, edge-case and invariant tests (Maven testSourceDirectory)
data/sample_bonds.csv          sample + deliberately bad rows
Dockerfile, Makefile, pom.xml  pinned build (Maven plugins, JUnit 5.10.2, base image tags)
SUBMISSION.md                  write-up
```