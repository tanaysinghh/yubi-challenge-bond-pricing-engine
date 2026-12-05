# High-Precision Bond Pricing Engine

Yubi Engineering Campus Challenge, Problem 1.

This engine prices fixed-coupon bonds with `BigDecimal` arithmetic at 34 significant digits. It computes:
- a price from a yield, and a yield from a clean price;
- accrued interest;
- Macaulay and modified duration, convexity and DV01, plus effective duration and convexity as a bump-and-reprice cross-check;
- the full cash-flow schedule.

It supports six day-count conventions, holiday calendars, business-day adjustment, stubs, end-of-month rolling, ex-coupon periods, and the SEBI rules for Indian corporate bonds.

The same jar runs in two modes:
- a **REST API** (Spring Boot), optionally with a small **web UI** on the same port;
- a **batch CLI**, which prices a CSV or JSON file in parallel and writes `out/results.csv` and `out/results.json`.

## Run it

```bash
make run
```

`make run` builds the Docker image and prices `data/sample-bonds.csv`. The build stage (`maven:3.9.16-eclipse-temurin-21-alpine`) runs `mvn -B clean verify`, so every test runs as part of it. The container then prints a summary and exits, and the results land in `out/`.

The sample has 50 bonds. 46 price successfully. The 4 rows whose ids start with `X` are deliberately invalid, and each one fails with its own error while the rest of the batch completes.

**Without `make` (Windows PowerShell or cmd):**

```bash
docker build -t bond-pricing-engine .
docker run --rm bond-pricing-engine
docker run --rm -v "%cd%/out:/app/out" bond-pricing-engine
docker run --rm -p 8080:8080 bond-pricing-engine --spring.profiles.active=server
```

The second command prints the summary. The third also writes the result files to `out/` on the host; in PowerShell use `${PWD}` instead of `%cd%`. The fourth starts the API.

**Without Docker** (JDK 21 only; the wrapper downloads Maven 3.9.16 and checks its SHA-256):

```bash
./mvnw clean verify
java -jar target/bond-pricing-engine-0.1.0.jar --spring.profiles.active=cli --input=data/sample-bonds.csv
java -jar target/bond-pricing-engine-0.1.0.jar
```

The second command runs the CLI. The third serves the API on port 8080. On Windows, use `mvnw.cmd`.

| Target | What it does |
|---|---|
| `make run` | Builds the image (tests included), prices the sample file, and writes `out/results.{csv,json}` |
| `make test` | `./mvnw -B clean verify` |
| `make stress-test` | The same, with the heavy pricing properties raised from 1,000 to 10,000 tries |
| `make bench` | JMH benchmarks (`-Pbench`), writing `target/jmh-results.json` |
| `make serve` | Web UI and API on `http://localhost:8080` (builds the `UI=on` image) |
| `make build-ui` | `./mvnw -B clean verify -Pui`: the jar with the web UI in it |
| `make stress` | Generates 100,000 bonds and prices them with the CLI |

### Measured

Two cold builds, with no build cache and no Maven repository, on the same machine but over different network conditions:
- **Run 1** was in Phase 3, on a link of about 0.5 MB/s, measured from the 196 MB Maven image pull.
- **Run 2** was in Phase 5, on a slower link of about 0.2 MB/s. That figure is inferred: the same dependency download took 318 s instead of 136 s.

| Step | Run 1 (about 0.5 MB/s) | Run 2 (about 0.2 MB/s) |
|---|---|---|
| Pull `maven:3.9.16-eclipse-temurin-21-alpine` (build stage, 196 MB compressed) | 411 s | not repeated (image present) |
| Pull `eclipse-temurin:21.0.13.1_2-jre-alpine` (runtime) | 77 s | not repeated (image present) |
| `docker build --no-cache` with base images present | **175 s** | **395 s** |
| &nbsp;&nbsp;of which `mvn dependency:go-offline` (network) | 136 s | 318 s |
| &nbsp;&nbsp;of which `mvn clean verify`: compile, tests, package | 34 s | 71 s (365 tests) |
| `docker run` on the sample (50 bonds, JVM start included) | **3 s** | not timed |
| Rebuild after a source change (dependency layer reused) | 33 s | 42 s (median of 4) |

Run 1 was made before Phase 4 added tests, so its suite was smaller; run 2 ran 365. The suite now has 370 tests. On the host, `./mvnw clean verify` (370 tests, Windows, OneDrive folder) takes 31 s on an idle machine and 60 s while Docker Desktop is running.

Run 1, the faster link:
- **Build plus run with base images present: 178 s** (175 s + 3 s). This is under the 3-minute target.
- **Fully cold, pulls included: 666 s** (411 s + 77 s + 175 s + 3 s). This is over the target, and almost all of it is download time.

On run 2's slower link, the build alone took 395 s, and 318 s of that was downloading.

**Estimate, not measured:** on a 10 MB/s link the fully cold path should take roughly 60–90 s. About 140 s of run 1's build is downloading, and everything else takes about 40 s. The runtime image is 345 MB uncompressed. `docs/benchmarks.md` has the details.

## Web UI (optional)

```bash
make serve
```

`make serve` builds the image with `--build-arg UI=on` and serves the UI and the API together on `http://localhost:8080`. The page is one screen, written in React 19 with Vite 8 and TypeScript 6 (`frontend/`), and has no UI library or chart library. It contains:
- **Bond form:** a preset selector (`IndianCorporateBond (SEBI)` or `Generic (ICMA)`), face value, coupon, frequency, day count, issue and maturity dates, settlement date, and a toggle between price from yield and yield from price.
- **Results:** clean, dirty and accrued per 100, yield, Macaulay and modified duration, convexity and DV01. Hover a figure to see all 34 digits.
- **Cash flows:** the table of remaining cash flows from `POST /api/v1/price` or `/yield`.
- **Price against yield:** an SVG chart of clean price across ±300 bp, from one `POST /api/v1/batch` call of 41 items. It has a crosshair tooltip, arrow-key navigation and a data table.
- **Errors:** RFC 7807 problems appear inline. The title and detail go in a banner, and each field error goes under its input.

Percentages are converted to the API's fractions by moving the decimal point in the string, never through a JavaScript number (`AI_AUDIT_LOG.md` C18).

The UI is opt-in because a cold Node build costs more than the default build can absorb. On this machine:
- **Maven:** `./mvnw -Pui` adds 74 s cold (Node download plus `npm ci`) and 2.7 s warm.
- **Docker:** the `UI=on` image adds a 121 s Node image pull and a 45 s `npm ci`.

With the default `UI=off`, the Node stage is an empty `scratch` stage that BuildKit never builds. The default image, `make run` and the container's CLI command are unchanged, and an A/B of the old and new Dockerfiles measured the same time (median 41.5 s vs 42.3 s with the dependency layer cached).

| Way to run it | Command |
|---|---|
| Docker | `make serve`, or `docker build --build-arg UI=on -t bond-pricing-engine:ui .` then `docker run --rm -p 8080:8080 bond-pricing-engine:ui --spring.profiles.active=server` |
| Host jar | `./mvnw clean verify -Pui` (downloads Node 24.23.0 into `frontend/node/`), then `java -jar target/bond-pricing-engine-0.1.0.jar` |
| Development | Start the API, then run `npm ci` and `npm run dev` in `frontend/`. Vite serves on `http://localhost:5173` and proxies `/api` to port 8080 |

## Architecture

```mermaid
flowchart LR
    subgraph Entry["Entry points (one jar)"]
        REST["api<br/>PricingController<br/>ProblemHandler"]
        CLI["cli<br/>CliCommand<br/>BatchFileRunner"]
    end
    subgraph App["Application"]
        SVC["PricingService<br/>validate → map → price"]
        MAP["RequestMapper<br/>ConventionParser"]
    end
    subgraph Batch["batch"]
        ENG["BatchPricingEngine<br/>fixed pool, ordered results"]
        RP["RequestPricer"]
        CACHE["CachingScheduleProvider<br/>Caffeine, bounded"]
    end
    subgraph Core["Pricing core (no Spring)"]
        PR["pricing<br/>BondPricer, DiscountSchedule, YieldSolver"]
        SCH["schedule<br/>CashFlowScheduleGenerator"]
        DOM["domain<br/>Bond, presets, PricingResult"]
        DC["daycount"]
        CAL["calendar"]
        TIME["time"]
        NUM["numeric<br/>Precision, BigMath"]
    end
    REST --> SVC
    CLI --> SVC
    SVC --> MAP
    SVC --> ENG
    ENG --> RP
    RP --> PR
    PR --> CACHE
    CACHE --> SCH
    SCH --> DOM
    PR --> DOM
    DOM --> DC
    DOM --> CAL
    DC --> TIME
    TIME --> NUM
    PR --> NUM
```

| Package | Contents |
|---|---|
| `numeric` | `Precision` (34-digit `MathContext`, solver limits) and `BigMath` (`ln`, `exp`, fractional powers at 50 internal digits) |
| `time` | `Frequency`, and `CouponCycle` for anchored rolling, the end-of-month rule and coupon-period geometry |
| `daycount` | The `DayCountConvention` strategies and an alias registry |
| `calendar` | `HolidayCalendar` (weekends, NSE) and `BusinessDayConvention` |
| `domain` | `Bond` and its builder, the `IndianCorporateBond` and `BondPreset` presets, `CashFlow`, `PricingResult` and `ExCouponDayType` |
| `schedule` | `ScheduleProvider` and `CashFlowScheduleGenerator` |
| `pricing` | `BondPricer`, `DiscountSchedule`, `YieldSolver`, `PricingConventions`, `DiscountDateMode` and `PriceBasis` |
| `batch` | `BatchPricingEngine`, `BatchRun`/`BatchOutcome`, `CachingScheduleProvider`/`ScheduleKey`, `RequestPricer` and `PricingRequest` |
| `api` | The controller, DTOs, Bean Validation constraints, request and response mappers, RFC 7807 problem mapping, and the decimal-as-string JSON module |
| `cli` | `CliCommand` (`cli` profile), streaming CSV/JSON input, the result writers, `RunSummary` and `StressDataGenerator` |
| `frontend/` (optional) | The React page. It calls `/api/v1` only, and `-Pui` or `UI=on` builds it into `static/` in the jar |

Dependencies point one way: entry points → `api` services → `batch` → `pricing` → `schedule` → `domain` → `daycount`/`calendar`/`time` → `numeric`. Nothing below `api` depends on Spring.

## Execution flow

### A request, from either entry point
1. **Binding.** JSON is bound to DTOs whose decimal and date leaves are **strings**, so `"0.05"` and `0.05` are both accepted and a malformed number cannot break binding for a whole batch. Unknown fields are rejected.
2. **Validation.** Bean Validation runs on each item. `@ValidDecimal` checks range, scale (≤ 40) and length; `@ValidDate` checks ISO dates in 1900–2200. Failures become field errors.
3. **Mapping.** `RequestMapper` builds the domain `Bond`:
   - start from the optional preset (`GENERIC` or `INDIAN_CORPORATE`);
   - apply any field overrides;
   - parse conventions through their alias registries;
   - derive settlement from `tradeDate` plus the settlement lag when no `settlementDate` is given.
4. **Pricing.** `RequestPricer` picks the `BondPricer` for the requested `PricingConventions` and runs a price-from-yield or yield-from-price.
5. **Result.** The response carries every amount per bond and per 100 of face value, with all decimals serialised as plain strings and no rounding.

### Batch
`BatchPricingEngine` runs on a fixed pool of platform threads, one per core, with a bounded queue and `CallerRunsPolicy` for back-pressure.
- Workers claim item indices from an `AtomicInteger` and write each outcome into its own slot of an `AtomicReferenceArray`. Output order equals input order without a sort.
- Each item runs inside its own `try`. A failure becomes that item's `ERROR` outcome with a problem type, and never affects another item.
- Per-item latency is recorded in nanoseconds. `BatchRun` reports p50 and p99 by nearest rank.

**Why not virtual threads?** Pricing is CPU-bound BigDecimal arithmetic with no blocking I/O. Virtual threads help when tasks wait; here they would only add scheduling overhead on the same number of carrier threads. A pool sized to the cores gives full CPU use and a hard bound on concurrency.

**Schedule cache.** `CachingScheduleProvider` is a bounded Caffeine cache (50,000 entries by default).
- It is keyed by `ScheduleKey`, an immutable record of exactly the terms that define a schedule: face, coupon, frequency, dates, day count, both business-day conventions, calendar, EOM, stub and the redemption-accrual flag.
- Terms that do not change the schedule, such as the settlement lag and the ex-coupon window, are left out of the key, so those bonds share an entry.
- Decimal scale is kept in the key, so cached output is textually identical to uncached output.
- Failed schedule builds are not cached.

### CLI
`--spring.profiles.active=cli` turns off the web server and runs `CliCommand`. The CLI:
1. streams the input in chunks of 10,000 (CSV or JSON, chosen by file extension);
2. prices each chunk through the same `PricingService` the API uses;
3. streams the results to `out/results.csv` and `out/results.json`;
4. prints a summary: count, failures, total time, throughput, p50 and p99 latency per bond, and cache hits.

A malformed CSV row becomes an error for that row and records its line number. An unknown column rejects the whole file, because it would affect every row.

```text
--input=data/sample-bonds.csv     CSV or JSON (array, or {"items": [...]})
--output-dir=out
--chunk-size=10000
--generate=100000 --output=data/stress-bonds.csv [--distinct-bonds=2000] [--seed=20261206]
```

The stress generator is deterministic for a given seed. Its output mixes:
- generic and Indian-preset bonds (40% Indian);
- every frequency and day count;
- stubs, EOM, ex-coupon and zero-coupon bonds;
- a 50/50 split of price and yield requests;
- 10% `ACTUAL_PAYMENT` discounting.

### Pricing maths (`BondPricer`)
1. **Current period.** `DiscountSchedule` finds the coupon period containing settlement S. Settling on a coupon date belongs to the next period, so accrued interest is 0.
2. **Accrued interest.** `AI = F·c·YF(s, S)`. Inside the ex-coupon window the coupon is dropped, so `AI = gross − coupon`, which is negative.
3. **Discount times, in coupon periods.**
   - `t₁ = L₁·(1 − a)`, where `a = YF(s, S) / YF(s, e)` and L is the period's length in coupon periods (1 for a regular period);
   - `t_k = t_{k−1} + L_k`;
   - a stub's L follows ICMA notional periods for ACT day counts, and is the 30/360 day count × f/360 for 30/360 (SIFMA, Excel `ODDLPRICE`);
   - when settlement falls inside a long stub, `t₁` is measured inside the notional period containing S, plus the rest of the stub.
4. **Dirty price.**
   - compounding: `P = Σ CF_k·(1 + y/f)^(−t_k)`;
   - when only one flow remains (configurable): simple interest, `P = CF/(1 + y·t/f)`.

   A regular period costs one multiplication by `1/(1+y/f)`. Only fractional steps call `exp`.
5. **Clean price.** `Clean = Dirty − AI`, by exact subtraction.
6. **Analytic sensitivities:**
   - `Macaulay = Σ(t/f)·PV / P`
   - `Modified = −P'/P`
   - `Convexity = P''/P`
   - `DV01 = −P'·1bp`
   - effective duration and convexity by ±1bp bump-and-reprice, as a cross-check
7. **Yield from clean price.** Newton-Raphson with the analytic derivative inside a shrinking bracket [−0.99, 10], falling back to bisection when a Newton step would leave the bracket. It stops when |Δy| ≤ 1e-20, after at most 200 iterations. An unattainable price returns `/problems/yield-not-found`.

### Cash flows paid on or before settlement

The buyer receives a flow only if its accrual date **and** its payment date both fall after settlement. A flow paid on or before settlement belongs to the seller in every discount mode. Preceding or Modified Following can roll a payment back onto or before settlement, which is how this happens.

Such a flow is handled exactly like an ex-coupon trade: its coupon is dropped from the buyer's flows and subtracted from accrued interest, so accrued can be negative. If the redemption itself was paid on or before settlement, nothing remains for the buyer and the request fails with `invalid-bond-terms`.

### Discount dates: `SCHEDULED` (default) vs `ACTUAL_PAYMENT`
- **`SCHEDULED`** discounts every flow to its unadjusted coupon date, which is the ICMA/SIFMA street convention. Quoted yields then do not move just because a coupon falls on a weekend, and regular periods are exactly one period apart, which keeps the fast path.
- **`ACTUAL_PAYMENT`** discounts each flow to the date the money actually arrives. Each flow's factor is multiplied by `(1+y/f)^-offset`, where the offset runs from the accrual end to the payment date in coupon periods. A coupon paid on Monday instead of Saturday is worth slightly less at a positive yield.

  This mode is closer to economic value, but its yields are not comparable with screen quotes. It costs one extra `exp` for each flow whose payment date moved.

## API

All decimals are returned as strings, and inputs accept strings or numbers. Errors are RFC 7807 `application/problem+json`:
- **400** for malformed JSON, unknown fields and validation failures, with a field list, and for an unknown convention, with the supported values;
- **422** for well-formed requests that cannot be priced: invalid bond terms, or no yield found.

A 500 is returned only for an unexpected internal failure; bad input never produces one.

| Method and path | Purpose |
|---|---|
| `POST /api/v1/price` | Price from a yield; the response includes the remaining cash flows |
| `POST /api/v1/yield` | Yield from a clean price (`priceBasis`: `PER_100`, the default, or `AMOUNT`) |
| `POST /api/v1/batch` | Up to 10,000 mixed items. Each result has `status` `OK` or `ERROR`, in input order |
| `GET /api/v1/conventions` | Supported conventions with aliases, presets and calendar coverage |
| `GET /actuator/health` | Liveness |

```bash
curl -s localhost:8080/api/v1/price -H 'Content-Type: application/json' -d '{
  "bond": {"preset": "INDIAN_CORPORATE", "faceValue": "1000000", "couponRate": "0.0895",
           "issueDate": "2013-11-13", "maturityDate": "2018-11-13"},
  "settlementDate": "2016-01-15", "yield": "0.09"}'
```

```bash
curl -s localhost:8080/api/v1/yield -H 'Content-Type: application/json' -d '{
  "bond": {"faceValue": 100, "couponRate": 0.0575, "frequency": 2, "dayCount": "30U/360",
           "issueDate": "2007-11-15", "maturityDate": "2016-11-15"},
  "settlementDate": "2008-02-15", "cleanPrice": "95.04287"}'
```

```bash
curl -s localhost:8080/api/v1/batch -H 'Content-Type: application/json' -d '{"items": [
  {"id": "a", "operation": "PRICE", "bond": {"faceValue": "1000", "couponRate": "0.05",
   "issueDate": "2024-01-15", "maturityDate": "2029-01-15"}, "settlementDate": "2025-03-01", "yield": "0.06"},
  {"id": "b", "operation": "YIELD", "bond": {"faceValue": "1000", "couponRate": "0.05", "dayCount": "ACT/366",
   "issueDate": "2024-01-15", "maturityDate": "2029-01-15"}, "settlementDate": "2025-03-01", "cleanPrice": "97"}]}'
```

In the batch example, item `b` comes back as `"status": "ERROR"` with `/problems/unknown-convention`, while item `a` is priced.

```bash
curl -s localhost:8080/api/v1/conventions
curl -s localhost:8080/actuator/health
```

### Request fields

| Field | Notes |
|---|---|
| `bond.preset` | `GENERIC` (default) or `INDIAN_CORPORATE`. Any field below overrides the preset |
| `bond.faceValue`, `bond.couponRate`, `bond.issueDate`, `bond.maturityDate` | Required. `couponRate` is a decimal (`0.05` = 5%) |
| `bond.frequency` | `ANNUAL`, `SEMI_ANNUAL`, `QUARTERLY`, `MONTHLY`, or `1`, `2`, `4`, `12` |
| `bond.dayCount` | See the conventions table below |
| `bond.calendar` | `WEEKENDS` or `NSE` |
| `bond.couponBusinessDayConvention`, `bond.maturityBusinessDayConvention` | `UNADJUSTED`, `FOLLOWING`, `MODIFIED_FOLLOWING`, `PRECEDING` |
| `bond.endOfMonth`, `bond.stubConvention` | Stub is `SHORT_FIRST`, `LONG_FIRST`, `SHORT_LAST` or `LONG_LAST` |
| `bond.settlementLagDays`, `bond.exCouponDays`, `bond.exCouponDayType` | Ex-coupon window counted in `BUSINESS_DAYS` or `CALENDAR_DAYS` |
| `bond.accrueToAdjustedMaturity` | The SEBI redemption rule |
| `settlementDate` or `tradeDate` | Exactly one. `tradeDate` plus the lag gives settlement on the bond's calendar |
| `yield` / `cleanPrice` + `priceBasis` | The input for price or yield |
| `pricing.discountDateMode`, `pricing.simpleInterestInFinalPeriod` | Pricing conventions |

## Supported conventions

| Kind | Values |
|---|---|
| Day count | 30U/360 (`30/360`, Bond Basis), 30E/360 (Eurobond Basis), ACT/360, ACT/365F, ACT/ACT ICMA, ACT/ACT SEBI |
| Frequency | Annual, semi-annual, quarterly, monthly |
| Calendars | Weekends only; NSE (Indian trading holidays 2025–2026) |
| Business-day | Unadjusted, Following, Modified Following, Preceding |
| Stubs | Short/long, first/last, with an end-of-month rule when the anchor is a month end |
| Ex-coupon | N business days, or N calendar days back to a record date |
| Indian corporate preset | SEBI circular CIR/IMD/DF-1/122/2016: ACT/ACT SEBI, annual, NSE, Following coupons, Preceding redemption with accrual to it, T+1, 15-calendar-day record date |

`AI_AUDIT_LOG.md` records every convention ambiguity, the standard chosen for it, and each flaw found in AI-generated logic.

## Numeric policy

- All arithmetic uses `BigDecimal` with `Precision.MATH_CONTEXT`: 34 significant digits (decimal128), HALF_EVEN rounding.
- `ln` and `exp` are computed at 50 internal digits and rounded to 34.
- No `double` appears in production pricing code. Results are never rounded to currency scale; that is left to the consumer.
- Parallel results equal sequential results exactly, and cached results equal uncached results exactly. Both are tested with `equals`, not a tolerance.

## Tests

`./mvnw clean verify` runs 370 tests in 31 s on an idle machine: 359, plus the 11 `heavy` properties at 1,000 tries. The tests live in `tests/java`, with fixtures in `tests/resources`.

- **Known values:** 12 cases taken from textbook, Fabozzi, Excel documentation examples, closed forms and the SEBI circular. Each row names its source.
- **jqwik properties** (10,000 tries, configured centrally in `pom.xml`):
  - schedule ordering and business-day adjustment;
  - yield → price → yield and price → yield → price round trips;
  - price strictly decreasing in yield;
  - clean + accrued == dirty exactly;
  - convexity > 0;
  - analytic duration ≈ bump-and-reprice;
  - par on a coupon date;
  - `ACTUAL_PAYMENT` invariants;
  - every valid bond settling before maturity prices in both discount modes, across all business-day conventions, both calendars, stubs, ex-coupon windows and settlements placed on payment dates;
  - BigMath identities.
- **API (MockMvc):** every endpoint, including malformed JSON, unknown fields, validation errors, unknown conventions, invalid terms, unattainable prices, batch limits and number-or-string input.
- **Batch:** order preserved, failure isolation, parallel == sequential exactly, nearest-rank percentiles.
- **Cache:** cached == uncached, hit statistics, scale-sensitive key, bound respected, and 16 threads × 2,000 lookups computing each key exactly once.
- **QuantLib parity:** 500 generated bonds against QuantLib 1.44 (see below).
- **CLI:** the sample file end to end (50 bonds, 46 OK, 4 expected failures, known values), chunked output equal to single-chunk output, malformed rows, an unknown header, stress-generator determinism, and the `cli` profile booting with no web server.

`PricingProperties` is the most expensive class. At 10,000 tries it alone took 87 s, which pushed the build past 90 s, so it is tagged `heavy` and runs at 1,000 tries by default. To run it at 10,000:

```bash
./mvnw clean verify -Pstress
```

jqwik 1.10.2 prints a message addressed to AI agents at the start of every run. It comes from the upstream library (`JqwikExecutor.printMessageForCodingAgents`), not from this submission, and does not affect test results, which are reported by Maven Surefire.

## Verified against QuantLib

`QuantLibParityTest` prices 500 bonds from `tests/resources/quantlib/reference.csv` and compares six metrics with QuantLib 1.44.
- `tools/quantlib/generate_reference.py` generates the file. It uses a fixed seed (20261206) and `requirements.txt` pins `QuantLib==1.44`. Python is not part of the build or the Docker image.
- The bonds cover:
  - every frequency;
  - 30U/360, 30E/360, ACT/360, ACT/365F and ACT/ACT ICMA;
  - all four stub types, EOM, settlement anywhere in a period, and 5% zero-coupon bonds;
  - tenors up to 30 years and yields from −1% to 30%.
- Both sides use the same conventions: compounding at the coupon frequency, unadjusted dates on a weekends-only calendar, no ex-coupon period, and compounding in the final period.

| Metric | Tolerance | 478 bonds compared directly (max / mean) | 13 bonds, 30/360 whole periods (max) | 9 bonds, ICMA notional periods (max) |
|---|---|---|---|---|
| Clean price per 100 | 1e-8 absolute | 3.8e-12 / 1.4e-13 | 9.4e-13 | 1.9e-13 |
| Dirty price per 100 | 1e-8 absolute | 3.8e-12 / 1.4e-13 | 9.4e-13 | 2.0e-13 |
| Accrued per 100 | 1e-8 absolute | 1.2e-14 / 5.2e-15 | 1.0e-14 | 1.1e-14 |
| Yield from clean price | 1e-10 absolute | 4.5e-15 / 3.7e-16 | 2.7e-15 | 1.3e-15 |
| Modified duration | 1e-8 relative | 8.3e-15 / 6.1e-16 | 7.7e-15 | 6.2e-16 |
| Convexity | 1e-8 relative | 1.2e-14 / 9.0e-16 | 1.1e-14 | 9.3e-16 |

QuantLib and this engine use different conventions on two narrow cases. In each case the comparison is aligned with QuantLib's own day counters, and the tolerances do not change:
- **30/360 whole periods (13 bonds).** QuantLib discounts with 30/360 year fractions, so a regular 31 Aug → 28 Feb period counts as 178/180 of a period. SIFMA, Excel `PRICE` and this engine count every regular period as exactly one.
- **ICMA notional periods (9 bonds).** Beyond a long final stub, QuantLib's `ActualActual(ISMA)` extends the notional period by adding months to the reference end, which drops the bond's cycle day (28 Aug instead of 31 Aug). ICMA Rule 251, and this engine, follow the coupon cycle.

Against plain QuantLib, those 22 bonds differ by up to 0.47 per 100 in price and 3.0e-3 in yield. The test prints that raw deviation too. `AI_AUDIT_LOG.md` C14–C17 covers:
- the two engine bugs this comparison found: long stubs interpolated linearly, and 30/360 stubs measured in actual days;
- how the convention alignment was settled.

The report is written to `target/quantlib-parity.txt`. ACT/ACT SEBI is not in QuantLib, so the SEBI known values cover it instead.

## Benchmarks

`make bench` (or `./mvnw verify -Pbench`) runs JMH 1.37 from `benchmarks/java`. Measured on an i7-13700HX with 24 threads and JDK 21.0.5:

| Benchmark | Result |
|---|---|
| Price from yield, 10y semi-annual, one thread | p50 180 µs, p99 293 µs (~5,400/s) |
| Yield from price, 10y semi-annual, one thread | p50 558 µs, p99 932 µs (~1,760/s) |
| Yield from price, monthly 30y | p50 4.8 ms, p99 6.9 ms |
| 100k batch, parallel, cache on | 10.8 s, **9,230 bonds/s** |
| 100k batch, parallel, cache off | 18.2 s (**cache speedup 1.68×**) |
| 100k batch, sequential, cache on | 108.5 s (**parallel speedup 10.0×**) |
| CLI end to end, 100k bonds, cold JVM, 1 GB heap | 15.4 s, 6,508 bonds/s, p50 1.60 ms, p99 26.3 ms per bond, 100,000/100,000 OK |

`docs/benchmarks.md` has the environment details, the per-iteration data, the latency breakdown by slice, and why the cache only pays off under parallel load.

## Extending

- **Day count:** implement `DayCountConvention` and register its aliases in `DayCountConventions`.
- **Holiday calendar:** add a `date,description` CSV under `src/main/resources/calendars/` and register it in `HolidayCalendars`.
- **Preset:** add a constant to `BondPreset`.

## Known limitations

- **NSE calendar.** It holds NSE equity **trading** holidays for 2025–2026 only. Other years fall back to weekends, and `GET /api/v1/conventions` reports the years covered. Trading holidays only approximate settlement holidays; production use needs the RBI/CCIL settlement calendar, refreshed every year.
- **Instrument scope.** Only fixed-rate, bullet bonds. There are no floaters, amortising or sinking-fund bonds, calls or puts, or inflation linkers.
- **Fixed rules.** The Indian record date is fixed at "coupon − N calendar days, rolled back to a business day", and the ex-coupon trade is assumed to settle after the record date (see `AI_AUDIT_LOG.md` C1). Issuers whose offer documents define it differently need an override.
- **Yield solver range.** The bracket is [−99%, 1000%]. Prices outside it return `yield-not-found`.
- **Batch size.** The REST batch accepts up to 10,000 items. Larger files go through the CLI, which streams in chunks.
- **Cold-JVM latency.** The first few thousand bonds after start-up run 5–10× slower while the JIT warms up. For the 50-bond sample this dominates the latency figures; see `docs/benchmarks.md` for warmed numbers.
- **API security.** The API has no authentication or rate limiting.
