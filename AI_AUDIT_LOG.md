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

**Update (Phase 2 review):** the 2024 NSE rows were removed because I couldn't verify them. 2025–2026 remain. As before, these are trading holidays and only approximate settlement holidays.

---

## Phase 2: SEBI conventions and pricing engine (2026-12-04)

### Decisions taken in review

| Topic | Decision | Source |
|---|---|---|
| Coupon date on a holiday | Accrue on unadjusted dates and pay on the next working day (Following). The coupon amount and the later schedule do not change. | SEBI circular **CIR/IMD/DF-1/122/2016 (11 Nov 2016)**, which superseded the 2013 rule that paid interest for the extra days. The citation was supplied in the reviewer's decision. |
| Redemption date on a holiday | Pay on the previous working day (Preceding), with interest accrued up to that date. | Same circular. Implemented as `Bond.maturityBusinessDayConvention` plus `accrueToAdjustedMaturity`. |
| Leap-year basis | ACT/ACT SEBI: a one-year period containing 29 Feb uses a 366-day basis for every coupon period inside it, whatever the frequency. | Same circular. The example bond (issue 13-11-2013, maturity 13-11-2018, 8.95%, face 10,00,000) pays 89,500 every year. That includes the 366-day year 2015-16 and the Sunday coupon of 13-11-2016, paid on 14-11-2016. |
| India preset | `IndianCorporateBond`: ACT/ACT SEBI, annual, NSE calendar, Following coupons, Preceding redemption with accrual to it, T+1. | Reviewer decision. |

### B1. ACT/ACT SEBI: where is the boundary of "the one-year period"?
- **Ambiguous:** "if 29 Feb falls within the one-year period" doesn't say which dates count as inside.
  - With a half-open window [start, end), the year 2024-02-29 → 2025-02-28 would contain the leap day. It has only 365 days, so a full annual coupon would come out as 365/366 of the coupon.
  - The year 2027-02-28 → 2028-02-29 would not contain the leap day. It has 366 days, so it would pay 366/365 of the coupon.
- **Diagnosed:** I worked through end-of-month anchors on 28/29 Feb by hand before coding.
- **Decision:** A leap day counts when it falls in **(start, end]**. That matches how actual days are counted, so every full one-year window is exactly 1.0. Unit tests pin both edge years.
- **Further decision:** The one-year windows roll annually from the coupon-cycle anchor, so for regular frequencies they line up with coupon dates. Without a cycle, the window ends on the accrual end date.

### B2. Redemption moved before the last coupon date
- **Wrong:** With Preceding on maturity and accrual to the adjusted date, a 2-day final stub can be adjusted back onto, or before, the previous coupon date. That would create a zero-length or negative accrual period.
- **Diagnosed:** I reasoned about the edge case while designing the redemption rule, then confirmed it with a test (issue Sat 2025-01-18, maturity Sun 2025-07-20, SHORT_LAST).
- **Fix:** Coupon dates on or after the adjusted redemption date are dropped, which merges the final periods.

### B3. Coupon paid after the bond had redeemed (found by jqwik)
- **Wrong:** With coupon convention Following and maturity convention Unadjusted, a coupon on Saturday 2000-06-03 was paid on Monday 06-05. The bond redeemed on Sunday 06-04, a day earlier.
- **Diagnosed:** `paymentDatesNeverGoBackwards` held at 1,000 tries and failed at 10,000. jqwik shrank the failure in 19 steps to a monthly zero-coupon bond. The shrunk sample is pinned as `noCouponIsPaidAfterTheRedemptionDate`.
- **Fix:** Coupon payment dates are capped at the redemption date, because nothing can be paid after the bond is gone. The property now passes at 20,000 tries.

### B4. Regular periods were not exactly one period in floating decimal
- **Wrong:** I first planned to measure discount time as `f × ACT/ACT ICMA year fraction`. For monthly bonds 1/12 is rounded, so `12 × (1/12)` ≠ 1. That would break the par identity, and it would also defeat the shortcut that multiplies the previous discount factor by 1/(1+y/f).
- **Diagnosed:** Design review of the discount-time formula against the par property.
- **Fix:** `CouponCycle.couponPeriodsBetween` returns overlap/length summed over notional periods. A regular period is 184/184 = exactly 1. ACT/ACT ICMA now delegates to it.

### B5. Fraction of the period elapsed can reach 1 under 30/360
- **Wrong:** The fraction of the period elapsed is `YF_DC(s, S) / YF_DC(s, e)`. Under 30/360, a period from the 29th to the 1st can count as many 30/360 days at S as at e. Under 30E/360 a 30th-to-31st period has zero days. That gives a ≥ 1, or a division by zero, while settlement is still inside the period.
- **Diagnosed:** I enumerated the 30/360 day-of-month rules for 1–3 day periods.
- **Fix:** If the day-count ratio is not in [0, 1), the actual-days ratio is used instead. The remaining time w then stays strictly positive.

### B6. The simple-interest final period has a different yield domain
- **Wrong:** The solver bracket assumed every price function is defined for y > −f. A simple-interest final period `CF/(1 + y·w/f)` is defined only for y > −f/w. That bound can be tighter than −0.99 when the final period is a long stub, and evaluating outside it divides by a non-positive number.
- **Diagnosed:** Derived from the formula when choosing the bracket.
- **Fix:** `PriceFunction.minimumYield()` reports each function's own domain. The bracket lower bound is `max(−0.99, 0.99 × minimumYield)`.

### B7. BigDecimal fractional powers
- **Approach:** `x^t = exp(t·ln x)`.
  - `ln`: write x as a·10^e, halve a into [0.75, 1.5), then sum the atanh series `ln m = 2Σ z^(2n+1)/(2n+1)` with `z = (m−1)/(m+1)`. Since |z| ≤ 0.2, each term is at least 25× smaller than the previous one. ln 2 and ln 10 are computed once by the same series.
  - `exp`: subtract round(x/ln2)·ln2 so that |r| ≤ 0.35, sum the Taylor series, then multiply by 2^k.
- **Precision:** Everything runs at 50 internal digits and is rounded to the 34-digit MathContext. The exponent t·ln x can reach a few thousand, which magnifies relative error by up to about 10^4. 50 − 4 is still more than 34 digits.
- **Cost:** Discounting needs one `ln` per yield evaluation. A regular coupon step costs one multiplication by `1/(1+y/f)`. Only fractional steps (the first period and stubs) call `exp`.
- **Verified:** ln 2, ln 10, ln(1e-30), e, e^−50, √2 and 1.03^−2.5 all match Python `decimal` to all 34 digits. jqwik checks `exp(ln x) = x`, `ln(xy) = ln x + ln y` and `x^(a+b) = x^a·x^b` to 1e-31.

### B8. Generated property generator produced invalid bonds
- **Wrong:** The schedule property generator built SEBI-style bonds with 1-day tenors. Their Preceding-adjusted redemption fell on or before issue, which `Bond` correctly rejects, so 7 properties errored.
- **Diagnosed:** jqwik reported `Adjusted redemption date must be after issue`. The engine was right and the generator was wrong.
- **Fix:** The generator drops the redemption adjustment when it would make the bond invalid.

### Conventions chosen for pricing (standard picked where the brief was open)
- **Street convention:** discounting uses scheduled (unadjusted) coupon dates, not business-day-adjusted payment dates. This matches ICMA and SIFMA.
- **Fractional first period:** `w = L·(1 − a)`, where L is the current period's length in coupon periods and a is the elapsed share measured with the bond's own day count. Under 30/360 this is SIFMA's DSC = E − A, and under ACT/ACT ICMA it is DSC/E.
- **Final period:** simple interest when one cash flow remains (SIFMA money-market method). This is configurable through `PricingConventions`.
- **Ex-coupon:** the window starts N business days before the scheduled coupon date. Settlement on or after that date is ex-coupon. Accrued interest becomes gross accrued minus the dropped coupon.
- **Units:** prices, accrued interest and DV01 are currency amounts for one bond of `faceValue`, not percentages of par. DV01 is −dP/dy × 1bp.
- **Yield solver:**
  - starting guess from the standard YTM approximation `(C + (F−P)/T) / ((F+P)/2)`;
  - bracket [−0.99, 10];
  - stops when |Δy| ≤ 1e-20, with at most 200 iterations;
  - throws `YieldNotFoundException` when the price is outside [P(10), P(lower)] or is not positive.
