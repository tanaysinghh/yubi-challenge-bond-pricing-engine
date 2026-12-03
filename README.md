# High-Precision Bond Pricing Engine

Yubi Engineering Campus Challenge, Problem 1.

> Status: **Phase 1 complete.** That covers the domain model, day-count conventions, holiday calendars and the cash-flow schedule generator. Pricing (phase 2), the REST API and the batch CLI (phase 3) are not built yet.

## Run

```bash
./mvnw clean verify
```

On Windows, run `mvnw.cmd clean verify`. The only prerequisite is JDK 21. The Maven wrapper downloads Maven 3.9.16 and checks it against a pinned SHA-256.

## Architecture

```
com.yubi.bondengine
├── numeric    Precision: the single MathContext (34 significant digits, HALF_EVEN)
├── time       Frequency, CouponCycle (anchored date rolling + end-of-month rule)
├── daycount   DayCountConvention strategy + 30U/360, 30E/360, ACT/360, ACT/365F, ACT/ACT ICMA
├── calendar   HolidayCalendar, weekend and NSE calendars, BusinessDayConvention
├── domain     Bond, CashFlow, PricingResult, StubConvention
├── schedule   CashFlowScheduleGenerator
├── pricing    (phase 2)
├── api        (phase 3)
└── cli        (phase 3)
```

Package dependencies are acyclic: `time` and `calendar` depend on nothing internal, `daycount` depends on `time`, `domain` depends on all three, and `schedule` depends on `domain`.

## Execution flow (schedule generation)

1. `Bond.couponCycle()` picks the anchor. That is the maturity date for `SHORT_FIRST`/`LONG_FIRST` and the issue date for `SHORT_LAST`/`LONG_LAST`.
2. `CouponCycle.dateAt(k)` rolls `k` periods from that anchor. Each date is computed from the anchor itself, never from the previous date, so a 31st never drifts to the 30th. If the end-of-month flag is set and the anchor is a month end, every rolled date snaps to month end.
3. The generator walks the cycle until it passes the issue date (backward) or the maturity date (forward). The leftover piece becomes the stub. `LONG_*` conventions merge that stub into the adjacent period.
4. For each accrual period, the year fraction uses **unadjusted** dates through the bond's `DayCountConvention`. ACT/ACT ICMA receives the coupon cycle so it can build notional reference periods for stubs. The coupon is `face × rate × yearFraction`.
5. The payment date is the unadjusted end date, adjusted by the bond's `BusinessDayConvention` against its `HolidayCalendar`. Principal goes on the final cash flow only.

## Numeric policy

- All money and rate arithmetic uses `BigDecimal` through `Precision.MATH_CONTEXT`, which is 34 significant digits (IEEE 754 decimal128) with banker's rounding.
- No `double` appears in production code.
- Intermediate values are never rounded to currency scale. Rounding happens only at presentation, which is phase 3.

## Extending

- **New day-count convention:** implement `DayCountConvention` (or extend `AbstractThirty360` / `ActualFixedDenominator`) and register its aliases in `DayCountConventions`.
- **New holiday calendar:** add a `date,description` CSV under `src/main/resources/calendars/` and register it in `HolidayCalendars`.

## Tests

All tests live in `tests/java`. Maven's `testSourceDirectory` points there, so `mvn test` picks them up.

- Unit tests check each convention against ISDA reference examples and hand-derived rule cases.
- Edge cases cover leap years, February month end, the 31st, issue on a month end, zero-length periods and maturity on a holiday.
- jqwik property tests cover schedules and business-day adjustments, at 1,000 tries per property by default (`tests/resources/junit-platform.properties`).

To stress the properties:

```bash
./mvnw test -Dtest='*Properties' "-DargLine=-Djqwik.tries.default=20000"
```

## Known limitations (phase 1)

- The NSE calendar holds **trading** holidays for 2024–2026 only. Years outside that range fall back to weekends only. The data is not the RBI/CCIL settlement calendar.
- Accrual always uses unadjusted dates (the ICMA bond convention). Accrual on adjusted dates, as in swaps, is not supported.
