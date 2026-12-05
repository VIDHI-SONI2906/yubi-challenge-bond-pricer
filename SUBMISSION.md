# Problem 1 - High-Precision Bond Pricing Engine

**Candidate Name:** Vidhi Soni

**Institution Name:** VIT Bhopal University

**College Roll Number:** 23BAI10552

**GitHub Repository Link:** https://github.com/VIDHI-SONI2906/yubi-challenge-bond-pricer

**Target Commit Hash:** a34c05878d5ded952b26d34053ef1630a90fe06a

## 1. Problem Definition
Price fixed-rate bullet bonds deterministically from term sheets: coupon, frequency, issue/maturity,
day-count convention, settlement date. Support both directions (yield -> price, price -> yield), accrued
interest, risk measures, and price elasticity, at batch throughput, with bit-reproducible output.

## 2. Solution Approach with Use Case
1. A desk analyst supplies a CSV of bonds with either a quoted yield or a quoted clean price.
2. The engine builds each bond's schedule, prices it, and returns clean/dirty price, accrued, yield,
   Macaulay/modified duration, convexity, DV01, yield elasticity and market value.
3. Invalid rows (matured bond, bad frequency, settlement before issue, malformed date) are rejected
   individually with a reason; valid rows still price.

Trade-offs: `double` + `StrictMath` on the hot path (fast, platform-independent) certified against a
60-digit `BigDecimal` oracle, instead of BigDecimal everywhere (roughly an order of magnitude slower).
No UI: the deliverable is an engine and CLI.

## 3. User Interface
CLI table plus a results CSV. Columns: `id,status,cleanPrice,dirtyPrice,accrued,yieldPct,macDur,modDur,convexity,dv01,yieldElasticity,marketValue,error`.

## 4. System Architecture & Technical Approach
- **Formula:** `Dirty = sum CF_j / (1+y/f)^(w+j)`, `w = days(settle,next)/days(prev,next)`, `Clean = Dirty - Accrued`.
  Accrued = current coupon x elapsed/total days in the period, under the bond's day count.
- **Schedule:** generated backwards from maturity, each date computed as `maturity - k*step months`
  (never iteratively, so month-end clamping cannot drift). End-of-month rule when maturity is a month-end.
  A non-coupon issue date creates a pro-rated short first coupon.
- **Conventions:** 30/360 (US bond basis), ACT/360, ACT/365F, ACT/ACT ICMA.
- **Yield solver:** Newton-Raphson inside a maintained bisection bracket [-50%·f, expanding upper bound].
  Price is strictly decreasing in yield, so the bracket always contains the root and termination is guaranteed.
- **Risk:** analytical duration, convexity, DV01 = ModDur x Dirty x 1bp, yield elasticity = -ModDur x y.
- **Demand elasticity:** `DemandCurve` fits a constant-elasticity curve Q = Q0(P/P0)^e from two observed
  (price, quantity) points. The brief does not define "price elasticity of demand", so I implemented both
  interpretations and state this assumption.
- **Batch:** stateless pricer + parallel streams; encounter order preserved.

## 5. Invariants, Concurrency & Edge Conditions
Invariants (all tested): price strictly decreasing in yield; clean = 100 when yield = coupon on a coupon
date (30/360, ICMA); dirty = clean + accrued with 0 <= accrued < coupon; principal repaid exactly once;
dates strictly increasing and contiguous; price -> yield -> price round-trips (|dy| < 1e-9 over 3,000
random bonds); analytical duration/convexity/DV01 match numerical derivatives; zero-coupon Macaulay
duration equals time to maturity; double path agrees with BigDecimal oracle within 1e-9 (2,000 bonds);
parallel output is bit-identical to sequential.
Edge cases: leap-day maturity, EOM drift, short first coupon, settlement on a coupon date, one day to
maturity, matured bond, negative yields, 200% yields, NaN/Infinity, zero/negative/unreachable prices,
malformed CSV rows.

## 6. Empirical Benchmarks
Environment: Windows 11, 16 cores, Java 23 (build target 21), 200,000 synthetic bonds (seed 42; 1-30y
maturity, all four frequencies and day counts, coupons 0-12%), half yield->price, half price->yield,
JIT warm-up excluded.
- Throughput: ~14,400 bonds/s sequential, ~150,200 bonds/s parallel (x10.5 speedup on 16 cores).
- Latency yield->price (us): p50 7.7, p95 47.7, p99 70.2. Price->yield: p50 60.8, p95 479.5, p99 722.2.
- Correctness: 0 errors; max recovered-yield error 9.9e-14; parallel == sequential bit-for-bit.

## 7. Trade-Off Analysis & Scalability Limits
- Speed vs. exactness: `double` hot path with a BigDecimal oracle on coupon dates only (BigDecimal has no
  fractional power), so mid-period parity is covered by round-trip and derivative tests instead.
- Not modelled: business-day adjustment of payment dates, 30/360 February end-of-month rules, call/put
  features, floating coupons.
- Bottlenecks at 10x scale: the schedule is rebuilt per pricing call (LocalDate arithmetic dominates for
  monthly 30-year bonds) and `StrictMath.pow` is slower than the intrinsic. Remedy: cache schedules per
  term sheet (re-price the same bond at many yields/settlements), vectorise discount factors, and shard
  batches across workers.

## 8. AI Assistance Audit Log
Tool: Claude (Anthropic) generated the initial code and tests; I reviewed and ran them.
Flawed outputs caught by the test suite (both were wrong test expectations, not engine bugs):
1. The first stub-coupon test used 75 days for 30/360 15 Oct -> 31 Dec. The US bond-basis rule only
   rewrites day 31 to 30 when the start day is 30/31, so the correct count is 76. Diagnosed by computing
   `DayCount.days` directly; the test and an explicit day-count assertion were fixed.
2. The DV01 test compared against a one-sided +1bp price change, which includes a convexity term (~3e-5)
   larger than the tolerance. Fixed with a central difference.
