# High-Precision Bond Pricing Engine

Yubi Engineering Campus Challenge, Problem 1.

> Status:
> - **Phase 1** (schedules, day counts, calendars) is complete.
> - **Phase 2** (pricing engine) is complete.
> - The REST API, the batch CLI and the Dockerfile come in phase 3.

## Run

```bash
./mvnw clean verify
```

On Windows, run `mvnw.cmd clean verify`. The only prerequisite is JDK 21. The Maven wrapper downloads Maven 3.9.16 and checks it against a pinned SHA-256.

## Architecture

```
com.yubi.bondengine
├── numeric    Precision (34-digit MathContext, solver limits), BigMath (ln, exp, fractional pow)
├── time       Frequency, CouponCycle (anchored rolling, EOM rule, coupon-period geometry)
├── daycount   DayCountConvention strategy: 30U/360, 30E/360, ACT/360, ACT/365F, ACT/ACT ICMA, ACT/ACT SEBI
├── calendar   HolidayCalendar, weekend and NSE calendars, BusinessDayConvention
├── domain     Bond, IndianCorporateBond preset, CashFlow, PricingResult, StubConvention
├── schedule   CashFlowScheduleGenerator
├── pricing    BondPricer, DiscountSchedule, YieldSolver, PricingConventions
├── api        (phase 3)
└── cli        (phase 3)
```

Package dependencies are acyclic:
- `numeric`, `time` and `calendar` depend on nothing internal (`time` uses only `numeric`);
- `daycount` depends on `time`;
- `domain` depends on `daycount`, `calendar` and `time`;
- `schedule` depends on `domain`;
- `pricing` depends on `schedule` and `domain`.

## Execution flow

### 1. Schedule
1. `Bond.couponCycle()` picks the anchor. That is the maturity date for `*_FIRST` stub conventions and the issue date for `*_LAST`.
2. `CouponCycle.dateAt(k)` rolls `k` periods from that anchor. Each date is computed from the anchor itself, so a 31st never drifts to the 30th. If the end-of-month flag is set and the anchor is a month end, every rolled date snaps to month end.
3. The generator walks the cycle past the issue date (backward) or past maturity (forward). The leftover piece is the stub, and `LONG_*` conventions merge it into the adjacent period.
4. Year fractions use **unadjusted** accrual dates and the bond's day count. The coupon is `face × rate × yearFraction`.
5. Coupon payment dates use the coupon business-day convention. They are capped at the redemption date, so nothing is paid after redemption.
6. The redemption date is maturity adjusted by the maturity convention. With `accrueToAdjustedMaturity` set (the SEBI rule), the final period accrues to the redemption date.

### 2. Pricing (`BondPricer`)
1. **Current period.** `DiscountSchedule` finds the period containing settlement S. Settling on a coupon date belongs to the next period, so accrued = 0.
2. **Accrued interest.** `AI = F·c·YF(s, S)`. Inside the ex-coupon window (`exCouponBusinessDays` before the coupon date) the coupon is dropped and `AI = gross − coupon`, which is negative.
3. **Discount times, in coupon periods.**
   - `t₁ = L₁·(1 − a)`, where `a = YF(s, S) / YF(s, e)` and L is the period's length in coupon periods (1 for regular periods, fractional for stubs);
   - `t_k = t_{k−1} + L_k`.
4. **Dirty price.**
   - compounding: `P = Σ CF_k·(1 + y/f)^(−t_k)`;
   - with simple interest when only the final cash flow remains (configurable): `P = CF/(1 + y·t/f)`.
5. **Clean price.** `Clean = Dirty − AI`, by exact subtraction.
6. **Analytic sensitivities:**
   - `Macaulay = Σ(t/f)·PV / P`
   - `Modified = −P'/P`
   - `Convexity = P''/P`
   - `DV01 = −P'·1bp`
   - effective duration and convexity by ±1bp bump-and-reprice, as a cross-check
7. **Yield from clean price.** `YieldSolver` runs Newton-Raphson with the analytic derivative inside a shrinking bracket [−0.99, 10]. When a Newton step would leave the bracket or the derivative is zero, it takes a bisection step instead. It stops when |Δy| ≤ 1e-20, with at most 200 iterations. If the price is unattainable it throws `YieldNotFoundException`.

`BondPricer`, `CashFlowScheduleGenerator`, `YieldSolver`, the calendars and the day-count conventions are all immutable and stateless. A single pricer can be shared across threads, which a test checks with a parallel stream.

## Numeric policy

- Money and rate arithmetic uses `BigDecimal` through `Precision.MATH_CONTEXT`, which is 34 significant digits (decimal128) with HALF_EVEN rounding.
- `ln`, `exp` and fractional powers are computed at 50 internal digits and rounded to 34. `AI_AUDIT_LOG.md` (B7) explains the method.
- No `double` appears in production code. Results are never rounded to currency scale; that happens only at presentation, in phase 3.

## Indian corporate bonds

`IndianCorporateBond.builder()` and `IndianCorporateBond.of(...)` apply the SEBI conventions from circular CIR/IMD/DF-1/122/2016:
- ACT/ACT SEBI day count (366-day basis for any one-year period that contains 29 Feb);
- annual coupons;
- NSE calendar;
- Following for coupon dates, Preceding for redemption, with interest accrued to the redemption date;
- T+1 settlement.

## Extending

- **New day-count convention:** implement `DayCountConvention` and register its aliases in `DayCountConventions`.
- **New holiday calendar:** add a `date,description` CSV under `src/main/resources/calendars/` and register it in `HolidayCalendars`.

## Tests

All tests live in `tests/java`, with fixtures in `tests/resources`.

- **Known values:** `tests/resources/pricing/known-values.csv` holds 12 cases with a `source` column for each expected value: textbook, Fabozzi, Excel PRICE / YIELD / DURATION / MDURATION / ACCRINT documentation examples, closed forms and the SEBI circular example.
- **jqwik properties:**
  - schedule ordering, principal placement and business-day adjustment;
  - round trips yield → price → yield and price → yield → price;
  - price strictly decreasing in yield;
  - clean + accrued == dirty exactly;
  - convexity > 0;
  - analytic duration ≈ bump-and-reprice;
  - par at yield = coupon on a coupon date;
  - BigMath identities.

To stress the properties:

```bash
./mvnw test -Dtest='*Properties' "-DargLine=-Djqwik.tries.default=20000"
```

## Known limitations

- The NSE calendar holds **trading** holidays for 2025–2026 only. Years outside that range fall back to weekends only. Trading holidays only approximate settlement holidays; a production engine should use the RBI/CCIL settlement calendar.
- The ex-coupon window is counted in business days. Indian record dates are usually counted in calendar days, which is not modelled yet.
- Discounting uses scheduled coupon dates (street convention), not actual payment dates.
