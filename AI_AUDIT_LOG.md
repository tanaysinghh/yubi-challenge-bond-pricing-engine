# AI Assistance Audit Log

This log records every flawed assumption or bug found in AI-generated logic, plus every convention ambiguity resolved by choosing a standard. It feeds section 8 of `SUBMISSION.md`.

**AI tools used.**
- **Claude Code** generated the implementation, the tests, the build files and the first drafts of these documents, working under my direction in my repository. It also ran most of the checks that exposed its own mistakes: tests, the stress runs, the QuantLib comparison and the headless-browser check.
- **Claude (chat)** reviewed designs, conventions and run reports with me.

Where an entry says Claude Code did something, the flawed logic came from Claude Code. Where it says "I", it records my own decision, review or check, usually carried out through Claude Code.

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
- **Wrong:** Claude Code's `addBusinessDays` property counted business days with `date.plusDays(1).datesUntil(settled)`. When the lag is 0 and the date is already a business day, `settled == date`, so the range end comes before its start and `datesUntil` throws.
- **Diagnosed:** jqwik shrank the failure to `2023-01-02 < 2023-01-03`, i.e. lag 0 on a Monday. The engine was correct; the test arithmetic was not.
- **Fix:** Count only when `settled` is after `date`, otherwise count 0.

### A4. Wrong hand-computed reference period length in a test
- **Wrong:** An expectation Claude Code generated for a sub-period bond (issue 2025-01-01, maturity 2025-03-01, semi-annual) used a 184-day notional period. The notional ICMA period is 2024-09-01 to 2025-03-01, which is **181** days.
- **Diagnosed:** Manual review of every hand-derived expected value before the first run.
- **Fix:** Expectation corrected to `59 / (2 × 181)`. The lesson: expected values in tests are derived and checked independently, never copied from engine output.

### A5. Alias normalisation assumption in a test
- **Wrong:** A test Claude Code wrote assumed `act_365_fixed` would resolve to ACT/365F. The normaliser strips whitespace, `_` and `-` but keeps `/`. The `/` is meaningful, because "30/360" and "30E/360" depend on it.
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

**Update (Phase 2 review):** my review decision was to remove the 2024 NSE rows, because I couldn't verify them (commit `4dce7b9`). 2025–2026 remain. As before, these are trading holidays and only approximate settlement holidays.

---

## Phase 2: SEBI conventions and pricing engine (2026-12-04)

### Decisions taken in review

| Topic | Decision | Source |
|---|---|---|
| Coupon date on a holiday | Accrue on unadjusted dates and pay on the next working day (Following). The coupon amount and the later schedule do not change. | SEBI circular **CIR/IMD/DF-1/122/2016 (11 Nov 2016)**, which superseded the 2013 rule that paid interest for the extra days. I supplied the citation with my review decision. |
| Redemption date on a holiday | Pay on the previous working day (Preceding), with interest accrued up to that date. | Same circular. Implemented as `Bond.maturityBusinessDayConvention` plus `accrueToAdjustedMaturity`. |
| Leap-year basis | ACT/ACT SEBI: a one-year period containing 29 Feb uses a 366-day basis for every coupon period inside it, whatever the frequency. | Same circular. The example bond (issue 13-11-2013, maturity 13-11-2018, 8.95%, face 10,00,000) pays 89,500 every year. That includes the 366-day year 2015-16 and the Sunday coupon of 13-11-2016, paid on 14-11-2016. |
| India preset | `IndianCorporateBond`: ACT/ACT SEBI, annual, NSE calendar, Following coupons, Preceding redemption with accrual to it, T+1. | My review decision. |

These four rows are my review decisions. The SEBI holiday rules and the preset are in commit `1c4e650`, and the decisions were recorded in commit `0a63ebe`.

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
- **Wrong:** Claude Code's schedule generator did not cap coupons at redemption. With coupon convention Following and maturity convention Unadjusted, a coupon on Saturday 2000-06-03 was paid on Monday 06-05. The bond redeemed on Sunday 06-04, a day earlier.
- **Diagnosed:** `paymentDatesNeverGoBackwards` held at 1,000 tries and failed at 10,000. jqwik shrank the failure in 19 steps to a monthly zero-coupon bond. The shrunk sample is pinned as `noCouponIsPaidAfterTheRedemptionDate`.
- **Fix:** Coupon payment dates are capped at the redemption date, because nothing can be paid after the bond is gone. The property now passes at 20,000 tries.

### B4. Regular periods were not exactly one period in floating decimal
- **Wrong:** Claude Code first planned to measure discount time as `f × ACT/ACT ICMA year fraction`. For monthly bonds 1/12 is rounded, so `12 × (1/12)` ≠ 1. That would break the par identity, and it would also defeat the shortcut that multiplies the previous discount factor by 1/(1+y/f).
- **Diagnosed:** Design review of the discount-time formula against the par property.
- **Fix:** `CouponCycle.couponPeriodsBetween` returns overlap/length summed over notional periods. A regular period is 184/184 = exactly 1. ACT/ACT ICMA now delegates to it.

### B5. Fraction of the period elapsed can reach 1 under 30/360
- **Wrong:** In Claude Code's pricing formula, the fraction of the period elapsed is `YF_DC(s, S) / YF_DC(s, e)`. Under 30/360, a period from the 29th to the 1st can count as many 30/360 days at S as at e. Under 30E/360 a 30th-to-31st period has zero days. That gives a ≥ 1, or a division by zero, while settlement is still inside the period.
- **Diagnosed:** I enumerated the 30/360 day-of-month rules for 1–3 day periods.
- **Fix:** If the day-count ratio is not in [0, 1), the actual-days ratio is used instead. The remaining time w then stays strictly positive.

### B6. The simple-interest final period has a different yield domain
- **Wrong:** Claude Code's solver bracket assumed every price function is defined for y > −f. A simple-interest final period `CF/(1 + y·w/f)` is defined only for y > −f/w. That bound can be tighter than −0.99 when the final period is a long stub, and evaluating outside it divides by a non-positive number.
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
- **Wrong:** Claude Code's schedule property generator built SEBI-style bonds with 1-day tenors. Their Preceding-adjusted redemption fell on or before issue, which `Bond` correctly rejects, so 7 properties errored.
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

---

## Phase 3: API, batch engine, CLI, Docker and benchmarks (2026-12-04)

### Decisions taken in review

| Topic | Decision |
|---|---|
| Ex-coupon window | `ExCouponDayType` gives `BUSINESS_DAYS` (the default) or `CALENDAR_DAYS`. The India preset uses 15 calendar days (record date). |
| Units | Amounts stay per bond. `cleanPricePer100`, `dirtyPricePer100`, `accruedPer100` and `dv01Per100` are added alongside them. Yield-from-price reads a clean price per 100 by default; `priceBasis=AMOUNT` reads an amount. |
| Discount dates | `DiscountDateMode.SCHEDULED` stays the default. `ACTUAL_PAYMENT` is opt-in. |
| jqwik tries | Core invariants run at 10,000 tries, set centrally in `pom.xml`. The heaviest class (`PricingProperties`) runs at 1,000 by default and at 10,000 under `-Pstress`. |

### C1. Record-date semantics for the 15-calendar-day window
- **Ambiguous:** "15 calendar days" does not say whether the record date itself is ex or cum, or what happens when it falls on a holiday.
- **Decision:** record date = coupon date − 15 calendar days, rolled **back** to a business day, because a record date has to be a day on which the register can be struck. The holder on the record date receives the coupon, so a trade is ex-coupon only if it settles **after** the record date. Business-day mode keeps the Phase 2 rule: ex from the N-th business day before the coupon.
- **Tests:** `IndianCorporateBondTest` pins the plain case, the case where the record date rolls back over a weekend, a configurable window, and a zero-day window, which means no ex-coupon period at all.

### C2. The test comparing the two discount modes had a wrong premise
- **Wrong:** The test was meant to show that SCHEDULED and ACTUAL_PAYMENT agree when no payment date is adjusted. Claude Code used a five-year bond with coupons on 15 January, assuming no coupon fell on a weekend. 2028-01-15 is a Saturday, so the modes legitimately differed and the test failed.
- **Diagnosed:** I printed the schedule. One payment date was 2028-01-17.
- **Fix:** The bond now matures on 2026-01-15, and the test first asserts that every payment date equals its accrual end, so the premise is checked rather than assumed. A jqwik property (`actualPaymentEqualsScheduledWhenNoPaymentDateMoves`) now covers the general case with unadjusted bonds.

### C3. ACTUAL_PAYMENT discounting lost the fast path (found by the 100k stress run)
- **Wrong:** Claude Code's first version moved every discount time onto its payment date and recomputed each step from those times. Once one coupon had been shifted, no step was exactly one period any more. Every flow then paid for a BigDecimal `exp`, instead of a single multiplication by `1/(1+y/f)`.
- **Diagnosed:** The 100k stress run had a p99 of 42.6 ms. Slicing the CLI's per-bond latencies showed the cause: ACTUAL_PAYMENT rows had a median of 5.7 ms against 0.84 ms for SCHEDULED, and a p99 of 130 ms against 33 ms. Monthly 30-year yield solves made it worse.
- **Fix:** Discount times stay on the scheduled grid. Each flow carries a signed payment offset (accrual end → payment date, in coupon periods), and its discount factor is multiplied by `(1+y/f)^-offset`. `exp` is now called only for flows whose payment date actually moved. Three jqwik properties check the change:
  - the yield round-trips under ACTUAL_PAYMENT;
  - with no adjusted dates, ACTUAL_PAYMENT gives a result identical to SCHEDULED;
  - paying later never raises the price at a positive yield.

  The closed-form test from C2 still passes unchanged.

### C4. Sample "unattainable price" row was attainable
- **Wrong:** The sample file needed a row that fails with `yield-not-found`. Claude Code first used a clean price of 500 per 100, assuming it lay outside the solver's bracket. For that bond, a yield of about −35% produces a price of 500, which is inside the bracket of [−0.99, 10]. The row priced successfully.
- **Diagnosed:** The sample run reported 47 OK instead of the expected 46.
- **Fix:** The row now uses 1,000,000 per 100, which is above P(−0.99) for that bond.

### C5. jqwik at 10,000 tries broke the 90 s budget
- **Wrong:** Claude Code assumed that raising every property to 10,000 tries would stay within about 90 s. `PricingProperties` alone took 87 s, and `clean verify` took 101 s.
- **Diagnosed:** Surefire per-class timings.
- **Fix:** `PricingProperties` is tagged `heavy` and runs in its own surefire execution at `jqwik.heavy.tries` (1,000 by default, 10,000 under `-Pstress`). All other properties stay at 10,000. The README documents the split.

### C6. Accrued interest of zero is not the string "0"
- **Wrong:** An endpoint test Claude Code wrote expected `"accruedInterest": "0"` on a coupon date. The engine keeps BigDecimal scale, so zero comes back as `"0.0000"`.
- **Diagnosed:** MockMvc assertion failure.
- **Fix:** The test asserts the value numerically (`^0(\.0+)?$`). The engine was deliberately left unchanged, because stripping scale would make output depend on a formatting choice.

### C7. Cache key had to keep BigDecimal scale
- **Ambiguous:** Should face values `1000` and `1000.00` share a cached schedule?
- **Decision:** No. Coupon amounts inherit their scale from the face value, so sharing a schedule would make the cached output textually different from the uncached output. `ScheduleKey` uses `BigDecimal.equals`, which compares scale. `CachingScheduleProviderTest.keyKeepsTheScaleOfEveryDecimalSoCachedOutputIsTextuallyIdentical` pins this. The cost is a few extra cache entries for inputs that differ only in scale.

### C8. Unknown JSON fields are rejected, not ignored
- **Ambiguous:** Spring's default ignores unknown properties.
- **Decision:** `FAIL_ON_UNKNOWN_PROPERTIES` is on. A typo such as `coupon_rate` would otherwise silently fall back to a default and price the wrong bond. The API returns 400 `/problems/malformed-request` naming the field. The CLI rejects unknown CSV columns for the whole file, because a bad header affects every row.

### C9. Batch validation is per item, not per request
- **Decision:** `items` is not `@Valid` on the envelope. Bean Validation runs inside the pipeline for each item, so a bad item gives an `ERROR` entry in its own position while every other item is priced. Only an envelope problem (no items, more than 10,000) rejects the whole request with 400. Decimal and date leaves are strings in the DTOs, so one bad number fails only its own item instead of failing JSON binding for the whole request.

### C10. Concurrency model for the batch engine
- **Decision:** a fixed platform-thread pool sized to the cores, with a bounded queue and `CallerRunsPolicy`, rather than virtual threads. Pricing is CPU-bound BigDecimal arithmetic with no blocking I/O, so virtual threads would add scheduling without adding throughput. Workers claim indices from an `AtomicInteger` and write results into an `AtomicReferenceArray`, so input order is preserved without sorting. `BatchPricingEngineTest.parallelPricingMatchesSequentialPricingExactly` checks the results with `equals`, not a tolerance.

### C11. Docker build image lacked `unzip`
- **Wrong:** Claude Code assumed the Temurin JDK image had what the Maven wrapper needs. It has `curl` and `tar` but not `unzip`, and without it `mvnw` switches to a `.tar.gz` distribution whose checksum does not match `distributionSha256Sum`.
- **Diagnosed:** I listed the tools in the pinned image and read the wrapper script before the first build.
- **Fix:** The build stage installed a pinned `unzip` package. C12 later replaced it.

### C12. First Dockerfile was network-bound and missed the 3-minute target
- **Wrong:** Claude Code's first build stage was `eclipse-temurin:21-jdk-noble`, plus `apt-get install unzip`, plus the Maven wrapper. It assumed the 3-minute budget would be spent on compiling and testing. It was spent on downloads. Measured cold on this machine (about 0.5 MB/s):

  | Step | Before |
  |---|---|
  | Pull the JDK and JRE base images | ~299 s |
  | `apt-get update` + `unzip` | 38 s |
  | Wrapper download of Maven + dependency resolution | ~105 s |
  | Compile + tests (348 then; 370 now) | ~30 s |
  | Package | ~16 s |
  | **Build total** | **505 s** |
  | Run on the sample | 3 s |

  The design had three problems:
  - The base image was the full noble JDK image.
  - Maven was downloaded twice: once as a distribution by the wrapper, then again as dependencies.
  - The `apt` step existed only to satisfy the wrapper's choice of zip over tar.gz.

  None of these served the build. Any source edit also re-downloaded every dependency, because resolution happened in the same layer as compilation, and the BuildKit cache mount does not survive `docker builder prune`.
- **Diagnosed:** Step timings from `docker build --progress=plain`.
- **Fix:**
  - The build stage is `maven:3.9.16-eclipse-temurin-21-alpine`, pinned by tag and digest. It is the same Maven version the wrapper pins, and it calls `mvn` directly. The wrapper download and the `apt` step are gone.
  - `pom.xml` is copied alone and `mvn dependency:go-offline` runs in its own layer, so a source change reuses the dependency layer.
  - The runtime stays `eclipse-temurin:21.0.13.1_2-jre-alpine`, pinned by digest, with non-root user 10001.
  - `.dockerignore` keeps `.git`, `target`, `out`, `docs`, `benchmarks`, IDE folders and the 12 MB stress file out of the context.
  - Tests still run in the build with the default profile.
- **After:** measured fully cold, after removing the project's images and base images and pruning the build cache:

  | Step | Before | After |
  |---|---|---|
  | Base image pulls | ~299 s | 488 s (411 + 77) |
  | `apt` | 38 s | — |
  | Maven + dependency resolution | ~105 s | 136 s (`go-offline` layer) |
  | Compile + tests (348 then; 370 now) + package | ~46 s | 34 s |
  | **`docker build` with base images present** | **~206 s** | **175 s** |
  | Run on the sample | 3 s | 3 s |
  | Rebuild after a source change | full rebuild | 33 s |

  The two runs used the same connection, but its bandwidth varied between them: the newer, smaller image took longer to pull. The pull times are therefore not comparable, and the remaining time is network time.

  With base images present, build plus run is 178 s, under the 3-minute target. Pulls included, it is not met at 0.5 MB/s. The README states this.

### C13. Cash flows paid on or before settlement were credited to the buyer, or rejected
- **Wrong:** The current period was chosen by accrual date alone. Its flow was given to the buyer even when Preceding or Modified Following had rolled the payment onto or before settlement, by which point the seller had already been paid.
  - In `SCHEDULED` mode this silently overpriced the bond by one coupon.
  - In `ACTUAL_PAYMENT` mode the engine threw instead of pricing.

  Both followed from Claude Code's assumption that a payment date is never earlier than its accrual date.
- **Diagnosed:** The 100k stress run had 3 `invalid-bond-terms` failures, all `ACTUAL_PAYMENT` requests whose coupon was rolled back onto settlement.
  - Claude Code proposed two ways forward: change the stress generator so that it no longer produced such bonds, or keep the three failures as a demonstration of failure isolation.
  - I reviewed the report with Claude (chat) and rejected both. I diagnosed an engine correctness bug: a cash flow paid on or before settlement belongs to the seller, so the engine must exclude it, not reject the bond.
  - I directed the fix: exclude such flows in every `DiscountDateMode`, leave the generator unchanged, add unit tests, and add a property that every valid bond prices.

  A new jqwik property (`SettlementProperties`) reproduced the `SCHEDULED` overpricing within 6 tries on the old code. Its shrunk sample: a monthly bond whose Saturday 2018-02-03 coupon is paid Friday 2018-02-02 and settled that same Friday, which the old code credited to the buyer.
- **Fix:** A flow reaches the buyer only if both its accrual end and its payment date are after settlement. Otherwise:
  - its coupon is dropped and subtracted from accrued interest, exactly as for an ex-coupon trade (`exCoupon` is reported `true`);
  - in `ACTUAL_PAYMENT` mode it has no payment offset.

  This applies in every discount mode. A bond is still rejected when its redemption itself was paid on or before settlement, because nothing is left for the buyer.
- **Tests:**
  - `BondPricerTest` covers:
    - a payment rolled onto settlement, giving a result identical to the equivalent ex-coupon bond in `SCHEDULED` mode, and pricing with a yield round trip in `ACTUAL_PAYMENT`;
    - a payment strictly before a settlement inside the period;
    - a payment the day after settlement, which stays with the buyer;
    - an ex-coupon window plus a rolled payment, where the coupon is removed once, not twice;
    - a redemption paid before settlement, rejected in both modes.
  - `SettlementProperties` (10,000 tries) generates bonds across:
    - all four business-day conventions for coupons and maturity;
    - both calendars, the SEBI redemption rule and both ex-coupon types;
    - stubs, EOM and 0–120-month tenors with odd days.

    Settlement is placed on payment dates, the day before them, the day before accrual ends, the day before maturity, or anywhere in between. Every such bond prices in both modes, and no flow paid on or before settlement carries any amount.
  - Claude Code's first version of the property's own generator was wrong. It allowed a settlement after the final accrual date but before a Following-adjusted redemption payment. That bond has already matured for a buyer settling then, so the engine correctly rejects it. The generator now bounds settlement by both dates.
- **Commits:** the fix, the unit tests and `SettlementProperties` are in `1624a09`, which does not touch the stress generator. The documentation and the rerun are in `5311ddf`.
- **Result:** the 100k stress run prices 100,000 of 100,000 with unchanged throughput (`docs/benchmarks.md`).


## Phase 4: QuantLib parity

The first run of `QuantLibParityTest` (500 bonds, QuantLib 1.44, tolerances 1e-8 per 100 on price and 1e-10 on yield) put 100 bonds outside tolerance: 88 with 30/360 and 12 with ACT day counts. Accrued interest already agreed to 1.2e-14 on every bond, which narrowed the search to discount time. Two causes were bugs in the engine and two were genuine convention differences.

### C14. Settlement inside a long stub was interpolated linearly across the whole stub
- **Wrong:** Claude Code computed the current period's discount time as `L·(1 − a)`, where `L` is the stub's length in coupon periods and `a` the elapsed day-count share of the whole stub. For a long stub that spans two notional periods, this spreads the elapsed time evenly across both, although ICMA measures each notional period separately. For ACT/ACT ICMA the two coincide, which is why the known-value tests never caught it. For ACT/365F and ACT/360 they do not, because `a` is a ratio of actual days over the whole stub.
- **Diagnosed:** QuantLib disagreed on long-stub bonds settling inside the stub. Splitting the stub at the cycle date reproduced QuantLib's time exactly.
- **Fix:** `DiscountSchedule.periodsRemaining` measures the remaining share inside the notional period that contains settlement, and adds the rest of the stub after it.
- **Test:** `DiscountScheduleTest.settlementInsideALongFirstStubDiscountsOnlyTheRestOfItsNotionalPeriod`. It covers an ACT/365F long first stub settled halfway through its second notional period. The expected discount times are exactly 0.5 and 1.5. The old code gives 0.504.

### C15. 30/360 stubs were measured in actual-day ICMA geometry
- **Wrong:** Every irregular period's length in coupon periods came from `CouponCycle.couponPeriodsBetween`, which measures actual days against the notional period. That is right for ACT/ACT ICMA. For 30/360 bonds, SIFMA, Excel `ODDLPRICE`/`ODDFPRICE` and QuantLib all measure a stub as its 30/360 day count over 360/f. Claude Code had applied one geometry to all day counts.
- **Diagnosed:** 75 of the 88 30/360 failures had a stub, and the error grew with the gap between actual days and 30/360 days.
- **Fix:** `DayCountConvention.measuresIrregularPeriodsInOwnDays()` is true for the 30/360 family. `DiscountSchedule.couponPeriods` then uses the day count's own year fraction × f for irregular periods. Regular periods are still exactly one.
- **Test:** `DiscountScheduleTest.thirty360ShortFinalStubIsMeasuredIn30360DaysNotActualDays`. The bond is a 30U/360 semi-annual with a 15 Jan to 15 Mar short final stub. That stub is 60/180 = 1/3 of a period, where actual-day geometry gives 59/181.

### C16. Flaws in the parity harness Claude Code wrote, and the two conventions left after the fixes
After C14 and C15, 22 bonds still disagreed. Claude Code made several mistakes before the harness handled them correctly:
- **Dropped redemption:** Claude Code built a custom QuantLib leg with the `Bond(settlementDays, calendar, faceAmount, maturity, issue, leg)` constructor, which silently omits the redemption. Four bonds were off by about 50 per 100 before the comparison exposed it. The generator now uses the `Bond(settlementDays, calendar, issue, coupons)` constructor, which adds it.
- **A loose bound in place of an explanation:** Claude Code's first way to handle the remaining bonds was a second, looser "known difference" bound of 0.1 per 100. That is a tolerance loosened per row, which the brief forbids. It was also wrong about the size: the worst bond differs by 0.47. I rejected it and it was removed.
- **A grouping that hid failures:** Claude Code flagged rows by predicting the difference instead of measuring it. One combined section of 20 flagged bonds masked seven ACT long-final failures, because the 30/360 rows dominated the maxima. They only appeared once each convention had its own section.
- **What was wrong:** Claude Code first assumed that custom reference periods would align QuantLib's ACT long-final stubs. They cannot, because the difference is inside QuantLib's day counter, not in the coupon's reference dates.

The two genuine convention differences are aligned by one comparison setting each. QuantLib's own day counters compute both sides:
- **`THIRTY_360_WHOLE_PERIODS` (13 bonds):**
  - QuantLib discounts on 30/360 year fractions, so a regular period such as 31 Aug → 28 Feb counts 178/180 of a period.
  - SIFMA and Excel `PRICE` count every regular period as exactly one, and so does this engine.
  - Aligned reference: QuantLib's cash flows and accrued interest, with regular periods counted as one and stubs measured by QuantLib's 30/360 day counter.
- **`ICMA_NOTIONAL_PERIODS` (9 bonds):**
  - Beyond a long final stub, QuantLib's `ActualActual(ISMA)` extends the notional period as `referenceEnd + n months`, which drops the bond's cycle day. For example, an end-of-month bond gets 28 Aug instead of 31 Aug.
  - ICMA Rule 251, and this engine, take notional periods from the bond's coupon cycle.
  - Aligned reference: QuantLib's `ActualActual(ISMA)` evaluated on each cycle notional period, with ACT/ACT ICMA long stubs split at the cycle date for the coupon amount.

A row is flagged only when the aligned value and plain QuantLib differ by more than 1e-9, and it is then compared with the aligned value at the same tolerances. On the other 478 bonds the aligned computation reproduces plain QuantLib. That gives an independent check that the alignment changes nothing else. The report also prints each flagged bond's raw deviation from plain QuantLib, so the size of each convention difference stays visible.

### C17. The C15 fix let a 30/360 stub have zero length
- **Wrong:** After C15, an irregular 30/360 period is measured as its 30/360 day count × f/360. Under 30/360 a one-day period from the 30th to the 31st has zero days, so a one-day stub got a discount time of zero. With one flow remaining, the simple-interest domain bound `−f/t` then divided by zero. This is the B5 trap again, one level up: Claude Code had guarded the elapsed-share ratio against 30/360 degeneracy but not the period length itself.
- **Diagnosed:** `SettlementProperties` (10,000 tries) failed on a fresh random seed during the final `./mvnw clean verify`. The earlier green run had not drawn this case. Shrunk sample: a 30U/360 annual bond, issued 2018-01-30, maturing 2018-01-31 and settled on issue.
- **Fix:** When the 30/360 length of an irregular period is not positive, `DiscountSchedule.couponPeriods` falls back to the actual-day ICMA geometry, which is always positive for a non-empty period. QuantLib parity is unchanged, because no reference bond has a zero-day 30/360 stub.
- **Test:** `DiscountScheduleTest.thirty360StubWithZero30360DaysFallsBackToActualDaysAndStillPrices` pins the shrunk sample: it prices at exactly 1,000 at a zero yield. The property passed five further random-seed runs.

## Phase 5: optional web UI

### C18. The UI build is opt-in, because Node would have slowed the default build
- **Measured:** `./mvnw clean package -DskipTests` takes 9.1 s. With `-Pui` and nothing cached, it takes 83 s: the pinned Node 24.23.0 download, then `npm ci` (22 s), then a 0.1 s Vite build. Even warm, `-Pui` adds 2.7 s. The brief's limit was about 30 s cold, so the UI is behind the `ui` Maven profile and the `UI=on` Docker build argument. `make run`, the default image and its CLI command are unchanged.
- **Trap avoided in Docker:** the obvious plan was to run `-Pui` inside the existing Maven build stage. `frontend-maven-plugin` downloads the glibc build of Node, which cannot run on the musl-based Alpine Maven image. With `UI=on`, the Dockerfile builds the frontend in a pinned `node:24.23.0-alpine` stage and copies `dist/` into `src/main/resources/static/`. With the default `UI=off`, that stage is an empty `scratch` stage. BuildKit never builds the Node stage, so the default build pulls no Node image.
- **Precision kept at the edge:** the form takes percentages, but the API takes fractions. Converting with JavaScript numbers would send values such as `0.07250000000000001`. `frontend/src/decimal.ts` moves the decimal point in the string instead, and rounds displayed values half-up as strings. The tooltip on each figure shows all 34 digits from the API.
- **Later:** I removed the UI from the submission in commit `61dfb62`.

### C19. Flaws the headless-browser check caught in Claude Code's first UI build
- **Overflowing input:** the Coupon input overflowed its half of the two-column row. A grid item's default `min-width: auto` let the input's intrinsic width win. Fixed with `min-width: 0` on the field and `width: 100%` on inputs.
- **Confusing error text:** a 150% coupon showed the API's "must be in [0, 1]" beside a field labelled in percent. The message now says what was sent: "must be in [0, 1] (sent as 1.5)".
- **Console noise:** the missing favicon caused a 404 on every load. The page now declares an empty inline icon.
- **The check's own harness:** Claude Code's first headless script used triple-click to select inputs. That did not select the text, so the typed values were appended and the run looked like a failure. Claude Code switched to select-all, typed again and re-checked: price from yield, yield from price, the ProblemDetail field errors, the crosshair tooltip, the dark and light schemes, and a 420 px layout.
- **Later:** I removed the UI from the submission in commit `61dfb62`.

## Fresh-clone check

### C20. `make run` lost its output mount under Git Bash on Windows, and the CLI hid the cause
- **Found by:** cloning the repo from GitHub into a temp folder and running the `make run` recipe there. The clone matched the working copy exactly: the same 162 tracked files with identical contents, LF everywhere except `mvnw.cmd` (CRLF by `.gitattributes`), no absolute paths, and no dependency on ignored files. The no-cache image build passed all 365 tests of the suite at that point.
- **Wrong:**
  - Claude Code's recipe mounted `-v "$(CURDIR)/out:/app/out"`. Git Bash rewrites a `host:container` argument as a Windows path list, so the bind mount silently did not happen. The container then ran as the host uid (197609) against the image's own `/app/out`, which belongs to user 10001, and exited 2.
  - The same thing happened from the project folder; the `out/` files there were stale results from an earlier run, which hid it. On Linux and macOS the recipe works as written.
  - The CLI printed only `Batch failed: out/results.csv`, because `AccessDeniedException`'s message is just the path.
- **Fix:**
  - The recipe uses `--mount "type=bind,source=$(CURDIR)/out,target=/app/out"`. Git Bash leaves that argument alone, and it is the same mount on Linux and macOS. Checked from Git Bash on both a `/c/...` path and a `/tmp/...` path.
  - File-system failures now print the file and the cause, for example `Batch failed: cannot access out/results.csv (permission denied)`.
- **Test:** `CliFailureMessageTest` covers the permission-denied message, other file-system reasons and ordinary failures.

## Final pre-submission review

### C21. A dirty price of exactly minus the face value divided by zero before the solver could reject it
- **Wrong:** Claude Code's `BondPricer` computed the initial yield guess `(C + (F − P)/T) / ((F + P)/2)` before the solver's check for a non-positive price. A request whose dirty price is exactly −F made `F + P` zero, so `BigDecimal.divide` threw `ArithmeticException` and the API answered 500. Validation does not stop such a request:
  - a 100% coupon, a long first stub and a 365-calendar-day record-date window make accrued interest lower than −F on the first ex-coupon day;
  - a positive clean price can then cancel the rest exactly, because the engine adds the clean amount and accrued interest without rounding.
- **Diagnosed:** I reviewed every path from validated input to an unchecked exception with Claude Code. An endpoint test reproduced the 500 (`/problems/internal-error`) on the unfixed code.
- **Fix:** `BondPricer` rejects a non-positive dirty target with `YieldNotFoundException` before computing the guess. The API now answers 422 `/problems/yield-not-found`.
- **Tests:**
  - `YieldEndpointTest.cleanPriceThatMakesTheDirtyPriceMinusFaceIsUnattainableNotAnInternalError` builds that request from the engine's own accrued interest;
  - `BondPricerTest.nonPositiveDirtyTargetHasNoYieldEvenWhenItCancelsTheFaceValue` covers dirty targets of −F, −F/2 and 0.

### C22. Smaller mismatches in what Claude Code generated
- **README status codes:** the README listed an unknown convention under 422. The code and its endpoint tests return 400 `/problems/unknown-convention`, which is right for a request naming an unsupported value. I corrected the README.
- **Pinning literals:** the Makefile tagged the default image `bond-pricing-engine:latest`, and `frontend/package.json` declared the Node engine as the range `>=22.12.0`. Neither changed what was installed, because Docker and Maven both pin Node 24.23.0. Both still broke the rule of no `latest` and no ranges. The image is now `bond-pricing-engine` and the engine is exactly `24.23.0`, in `package.json` and in the lockfile. The frontend, and that engine pin with it, was later removed in commit `61dfb62`.
- **Dead code:** six methods were never called: `BatchRun.sortedLatencies`, the two `PricingRequest` factories, `CachingScheduleProvider.maximumSize` and `invalidateAll`, and `RequestPricer.schedules`. I removed them.
