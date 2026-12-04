# Submission Header: Problem 1 – High-Precision Bond Pricing Engine

**Candidate Name:** Tanay Singh
**Institution & Roll Identifier:** VIT Bhopal University | 23BCE11211
**GitHub Repository Link:** https://github.com/tanaysinghh/yubi-challenge-bond-pricing-engine
**Target Commit Hash:** TBD-FREEZE

## 1. Problem Definition

A bond pricer turns terms, settlement and a yield or price into prices, accrued interest, yield and risk measures that counterparties reproduce exactly. It must guarantee clean plus accrued equals dirty, price and yield invert, dates follow stated conventions, and each flow belongs to exactly one of buyer or seller. A 1e-6 error per 100 on ₹500 crore is ₹50, and binary rounding of accrued interest breaks settlement.

## 2. Solution Approach with use case

A user submits a bond (or the Indian preset), settlement date, and yield or clean price, and gets price, yield, duration, convexity and DV01. Trade-offs:
- **BigDecimal over double:** exact to 34 digits; slower, yet 9,230 bonds/s in parallel.
- **Scheduled over actual payment dates:** the ICMA/SIFMA street convention, matching screen quotes; `ACTUAL_PAYMENT` is opt-in.
- **Fixed pool over virtual threads:** pricing is CPU-bound and never blocks, so virtual threads add only scheduling.

## 3. User Interface Design

Two interfaces, no UI required: a REST API (`POST /api/v1/price`, `/yield`, `/batch`; `GET /api/v1/conventions`; RFC 7807 errors; decimals as strings) and a streaming CSV/JSON CLI (`make run` prices the sample in Docker). A UI can later wrap the API.

## 4. System Architecture & Technical Approach

Dirty price `P = Σ CFₖ(1 + y/f)^(−tₖ)`, with `tₖ` in coupon periods over ICMA notional periods. 30/360 stubs are measured in 30/360 days. Yield: Newton-Raphson with analytic derivative, falling back to bisection inside a shrinking bracket, to |Δy| ≤ 1e-20.

Day counts, calendars and business-day rules are strategy-pattern classes. The Indian preset follows SEBI circular CIR/IMD/DF-1/122/2016: a 366-day basis for years containing 29 February, Following coupons without extra interest, Preceding redemption accruing to that date, and a 15-day record date.

## 5. Invariants, Concurrency & Edge Conditions

jqwik invariants (10,000 tries): clean plus accrued equals dirty; yield and price round-trip; price falls as yield rises; convexity is positive; analytic duration matches bump-and-reprice; par on coupon dates; monotonic payment dates; every valid bond prices in both discount modes; and parallel and cached results equal sequential and uncached results exactly.

**Headline (B3).** The payment-date property passed at 1,000 tries but failed at 10,000. jqwik shrank it to a monthly bond whose Saturday coupon, rolled Following, was paid on the Monday after its Sunday redemption. Coupons are now capped at redemption.

Concurrency: workers claim indices atomically and write into an ordered result array; the cache computes each schedule once.

Edge cases: stubs, end-of-month, leap years, ex-coupon (negative accrued), coupons rolled onto settlement (seller's), 30/360 day-31 rules, negative yields, unattainable prices.

## 6. Empirical Benchmarks & Performance Metrics

**Environment:** i7-13700HX (16 cores, 24 threads), 16 GB, Windows 11 10.0.26300, Temurin 21.0.5, JMH 1.37, Docker Desktop 29.8.2 (24 CPUs, 7.6 GiB).

- **Single 10-year bond:** price p50 180 µs, p99 293 µs; yield p50 558 µs.
- **100k batch (JMH):** 10.8 s (9,230 bonds/s); parallel speedup 10.0×, cache 1.68×.
- **100k CLI stress run:** 100,000/100,000 priced in 14.9 s; p50 1.56 ms, p99 24.5 ms.
- **Docker:** 178 s to build and run with base images present; 666 s fully cold on a measured ~0.5 MB/s link; about 60–90 s on a 10 MB/s link (estimate).

QuantLib 1.44 parity, 500 bonds (tolerances: price 1e-8 per 100, yield 1e-10):

| Metric | Max deviation |
|---|---|
| Clean price | 3.8e-12 |
| Accrued | 1.2e-14 |
| Yield | 4.5e-15 |
| Modified duration | 8.3e-15 |
| Convexity | 1.2e-14 |

22 bonds are compared after aligning two documented convention differences.

## 7. Trade-Off Analysis & Scalability Limits

At 10× load:
- **CPU:** BigDecimal `exp` dominates; a monthly 30-year bond costs 12× a 10-year one. Remedy: cache discount factors, or double with BigDecimal verification where 1e-8 suffices.
- **Output:** JSON is about 900 MB per million results. Remedy: a streaming writer.
- **One node:** the engine is stateless, so it scales horizontally.
- **Calendars:** NSE covers only 2025–2026. Remedy: a maintained feed.

## 8. AI Assistance Audit Log

Claude Code (implementation, tests) and Claude (review). `AI_AUDIT_LOG.md` lists every flaw; three examples:

- **C13.** The AI assumed payments never precede accrual dates, so a coupon rolled onto settlement went to the buyer or was rejected. Three stress-run failures exposed it; such flows now go to the seller, guarded by a jqwik property.
- **C15.** The AI measured 30/360 stubs in actual days. QuantLib parity traced 75 of 88 30/360 failures to it; stubs now use 30/360 days, per SIFMA.
- **C16.** The AI proposed a 0.1 bound for unexplained rows, silently loosening tolerance, and a grouping that hid seven failures. Aligned references at unchanged tolerances replaced both.
