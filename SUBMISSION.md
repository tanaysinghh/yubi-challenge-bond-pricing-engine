# Submission Header: Problem 1 – High-Precision Bond Pricing Engine

**Candidate Name:** Tanay Singh
**Institution & Roll Identifier:** VIT Bhopal University | 23BCE11211
**GitHub Repository Link:** https://github.com/tanaysinghh/yubi-challenge-bond-pricing-engine
**Target Commit Hash:** TBD-FREEZE

## 1. Problem Definition

A bond pricer turns terms, settlement and a yield or price into prices, accrued interest and risk measures that counterparties must reproduce exactly: clean plus accrued equals dirty, price and yield invert, and each flow belongs to one party. A 1e-6 error per 100 on ₹500 crore is ₹50.

## 2. Solution Approach with use case

1. An analyst posts bond terms (or the Indian preset), a settlement or trade date, and a yield or clean price.
2. The engine validates, builds the schedule, and returns prices, accrued, yield, durations, convexity, DV01 and cash flows as decimal strings.
3. The CLI prices files in parallel; a bad row fails alone.

My trade-offs:
- **BigDecimal over double:** exact to 34 digits; slower, yet 9,230 bonds/s in parallel.
- **Scheduled over actual payment dates:** the ICMA/SIFMA street convention, matching screen quotes; `ACTUAL_PAYMENT` is opt-in.
- **Fixed pool over virtual threads:** CPU-bound pricing never blocks, so virtual threads would only add scheduling.

## 3. User Interface Design

A REST API (`POST /api/v1/price`, `/yield`, `/batch`; `GET /api/v1/conventions`; RFC 7807 errors; decimals as strings), a streaming CSV/JSON CLI, plus an opt-in React page (`make serve`): results, cash flows, price-yield curve, inline errors.

## 4. System Architecture & Technical Approach

Dirty price `P = Σ CFₖ(1 + y/f)^(−tₖ)`, with `tₖ` in coupon periods over ICMA notional periods; 30/360 stubs count 30/360 days. Yield: Newton-Raphson with analytic derivative, bisection fallback in a shrinking bracket, to |Δy| ≤ 1e-20.

The Indian preset follows SEBI circular CIR/IMD/DF-1/122/2016: 366-day basis for years containing 29 February, Following coupons without extra interest, Preceding redemption with accrual, 15-day record date.

- **Data structures:** immutable records; sorted holiday sets; a bounded Caffeine cache keyed by schedule-defining terms; strategies for day counts, calendars and date rolling.
- **Primitives:** a 34-digit `MathContext`; a core-sized thread pool with back-pressure; workers claim indices atomically into an `AtomicReferenceArray`, keeping input order without locks.

## 5. Invariants, Concurrency & Edge Conditions

jqwik invariants (10,000 tries; `PricingProperties` 1,000 unless `-Pstress`): clean plus accrued equals dirty; price-yield round trips; price falls as yield rises; positive convexity; analytic duration matches bump-and-reprice; par on coupon dates; monotonic payment dates; every valid bond prices in both discount modes; parallel and cached results equal sequential, uncached ones exactly.

**Headline (B3):** at 10,000 tries, not 1,000, jqwik found a coupon paid after redemption; coupons are now capped at redemption.

Edge cases: stubs, end-of-month, leap years, ex-coupon (negative accrued), coupons rolled onto settlement (seller's), 30/360 day-31 rules, negative yields, unattainable prices.

## 6. Empirical Benchmarks & Performance Metrics

**Environment:** i7-13700HX (16 cores, 24 threads), 16 GB, Windows 11 10.0.26300, Temurin 21.0.5, JMH 1.37, Docker Desktop 29.8.2 (24 CPUs, 7.6 GiB).

- **Single 10-year semi-annual 30U/360 bond, one warm thread:** price p50 180 µs, p99 293 µs; yield p50 558 µs.
- **100k batch (JMH)** over 2,000 generated bonds (seed 20261206; 40% Indian; half yield solves): 10.8 s (9,230 bonds/s); parallel speedup 10.0×, cache 1.68×.
- **100k CLI stress run** (cold JVM, I/O included): all 100,000 priced in 15.4 s; p50 1.60 ms, p99 26.3 ms.
- **Docker** (measured on a ~0.5 MB/s link): 178 s build and run with base images cached; 666 s fully cold; an estimated 60–90 s at 10 MB/s.

**QuantLib 1.44 parity, 500 bonds** (tolerances: price 1e-8 per 100, yield 1e-10). Maximum deviations: clean price 3.8e-12, accrued 1.2e-14, yield 4.5e-15, modified duration 8.3e-15, convexity 1.2e-14. 22 bonds use two documented, aligned convention differences.

## 7. Trade-Off Analysis & Scalability Limits

At 10× load:
- **CPU:** BigDecimal `exp` dominates; a monthly 30-year bond costs 12× a 10-year one. Remedy: cache discount factors, or use double with BigDecimal verification where 1e-8 suffices.
- **Output:** JSON is about 900 MB per million results. Remedy: compressed or columnar output.
- **One node:** the stateless engine scales horizontally.
- **Calendars:** NSE covers only 2025–2026. Remedy: a maintained feed.

## 8. AI Assistance Audit Log

Claude Code generated code, tests and drafts under my direction; Claude reviewed designs. `AI_AUDIT_LOG.md` lists every flaw. Two examples:

- **C13.** Claude Code assumed payments never precede accrual, so coupons rolled onto settlement went to the buyer. Three stress-run failures exposed it; I ruled it an engine bug. Such flows now go to the seller, guarded by a jqwik property.
- **C16.** Claude Code proposed a 0.1 bound for unexplained rows, loosening tolerance, and a grouping that hid seven failures. I rejected both for aligned references at unchanged tolerances.
