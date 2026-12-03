# AI Assistance Audit Log

This log records every flawed assumption or bug found in AI-generated logic, plus every convention ambiguity resolved by choosing a standard. It feeds section 8 of `SUBMISSION.md`.

Each entry has the same fields: **what was wrong / ambiguous**, **how it was diagnosed**, and **the fix or decision**.

---

## Phase 1: domain, day count, calendars, schedule (2026-12-03)

### A1. JUnit version conflict between Spring Boot and jqwik
- **Wrong:** Spring Boot 3.5.16's BOM manages JUnit Jupiter 5.12.2, which is JUnit Platform 1.12. jqwik 1.10.2's engine declares a dependency on JUnit Platform 1.14.4. Taking both defaults would mix platform versions on the test classpath.
- **Diagnosed:** I read the published POM/Gradle module metadata for `spring-boot-dependencies:3.5.16` and `jqwik-engine:1.10.2` before writing the build.
- **Fix:** Override `junit-jupiter.version` to 5.14.4 in `pom.xml`, which aligns everything on Platform 1.14.4.

### A2. "Schedule dates strictly increasing" does not hold for adjusted payment dates
- **Wrong:** The brief asked for a property that schedule dates are strictly increasing. That holds for unadjusted accrual dates but not for adjusted payment dates. A short final stub of one day can start on a Saturday and end on a Sunday, and under Following both coupons then pay on the same Monday.
- **Diagnosed:** I reasoned about what business-day adjustment guarantees. Following, Preceding and Modified Following are all monotone non-decreasing, but none is strictly increasing. I then confirmed it with a concrete bond: issue 2025-01-19, maturity 2025-07-20, `SHORT_LAST`, both payments on 2025-07-21. That bond is pinned in `CashFlowScheduleGeneratorTest.oneDayFinalStubOverAWeekendSharesItsPaymentDateWithThePreviousCoupon`.
- **Fix:** The property is split three ways:
  - accrual dates are contiguous and strictly increasing for all bonds;
  - payment dates are non-decreasing for all bonds;
  - payment dates are strictly increasing for regular (stub-free) bonds.

### A3. Generated property test crashed on a zero settlement lag
- **Wrong:** The `addBusinessDays` property counted business days with `date.plusDays(1).datesUntil(settled)`. When the lag is 0 and the date is already a business day, `settled == date`, so the range end comes before its start and `datesUntil` throws.
- **Diagnosed:** jqwik shrank the failure to `2023-01-02 < 2023-01-03`, i.e. lag 0 on a Monday. The engine was correct; the test arithmetic was not.
- **Fix:** Count only when `settled` is after `date`, otherwise count 0.

### A4. Wrong hand-computed reference period length in a test
- **Wrong:** A generated expectation for a sub-period bond (issue 2025-01-01, maturity 2025-03-01, semi-annual) used a 184-day notional period. The notional ICMA period is 2024-09-01 to 2025-03-01, which is **181** days.
- **Diagnosed:** Manual review of every hand-derived expected value before the first run.
- **Fix:** Expectation corrected to `59 / (2 × 181)`. The lesson: expected values in tests are derived and checked independently, never copied from engine output.

### A5. Alias normalisation assumption in a test
- **Wrong:** A test assumed `act_365_fixed` would resolve to ACT/365F. The normaliser strips whitespace, `_` and `-` but keeps `/`. The `/` is meaningful, because "30/360" and "30E/360" depend on it.
- **Diagnosed:** The test failed with "Unknown day-count convention".
- **Fix:** Test input changed to `act/365_fixed`. The normaliser was deliberately left as is.

### A6. "Sum of year fractions ≈ tenor" needs a per-convention tolerance
- **Wrong:** A single tolerance cannot work. ACT/360 overstates a calendar year by about 5.25 days, so a 10-year bond sums to about 10.146, not 10.
- **Diagnosed:** Derived from each convention's definition.
- **Fix:** There are now two properties. Additivity (sum of period fractions equals the whole-life fraction) is checked at 1e-25 for ACT/ACT ICMA, 30E/360, ACT/360 and ACT/365F. Tenor closeness for regular bonds uses a bound derived per convention: ICMA exact, 30E/360 ≤ 3 days, 30U/360 ≤ 3 days/year, ACT/365F ≤ 0.25 days/year, ACT/360 ≤ 5.25 days/year, each plus 3 days for month-length variation.

### Convention ambiguities resolved (standard chosen)

| Topic | Ambiguity | Decision |
|---|---|---|
| 30/360 US | Do the February end-of-month rules always apply, or only for EOM instruments? | SIA 30U/360: the February rules apply only when the bond's EOM rule is in effect (flag set **and** coupon-cycle anchor is a month end). Without EOM it equals ISDA 2006 §4.16(f) "30/360 / Bond Basis", so `30/360` is an alias. |
| 30/360 European | 30E/360 (ISDA §4.16(g), Eurobond Basis) or 30E/360 ISDA (§4.16(h), February end treated as 30 except at maturity)? | §4.16(g) Eurobond Basis: both day-of-month values are capped at 30. |
| ACT/ACT | ISDA, ICMA or AFB variant? | ICMA Rule 251 as specified. Stubs are split into notional regular periods rolled from the bond's own coupon cycle, so long stubs sum one fraction per notional period. Checked against the ISDA 1998 "EMU and market conventions" examples. |
| End-of-month rule | Does it apply whenever the flag is set? | ISDA/ICMA: only when the anchor date is the last day of its month. The flag has no effect otherwise. |
| Accrual vs payment dates | Accrue on adjusted or unadjusted dates? | ICMA bond convention: accrue on **unadjusted** dates and pay on adjusted dates. Indian SEBI rules for corporate bonds paid on a holiday may treat the extra days differently. This is flagged for review before phase 2. |
| Business days, `addBusinessDays(d, 0)` | Return `d` unchanged, or roll? | Roll forward to a business day, since T+0 settlement cannot land on a holiday. |
| NSE calendar data | Trading holidays or settlement holidays? Years covered? | NSE equity **trading** holidays for 2024–2026 from the official circular lists, cross-checked against two secondary sources for 2026. Other years fall back to weekends only. A production engine should use the RBI/CCIL settlement calendar. |
