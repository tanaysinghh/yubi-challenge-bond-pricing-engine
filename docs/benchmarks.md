# Benchmarks

All figures were measured on 2026-12-04 at commit `c956d45` plus the bench profile. To reproduce them, run `make bench` or `./mvnw -B verify -Pbench`. Raw JMH output is written to `target/jmh-results.json`.

## Environment

| | |
|---|---|
| CPU | Intel Core i7-13700HX: 16 cores (8 performance + 8 efficiency), 24 hardware threads, 2.1 GHz base |
| RAM | 16 GB (about 4 GB free when the runs started) |
| OS | Windows 11 Home 10.0.26300 |
| JDK | Eclipse Temurin 21.0.5+11, HotSpot Server VM, default GC (G1) |
| JMH | 1.37, blackhole mode `compiler` |
| Docker | Docker Desktop 29.8.2, VM with 24 CPUs and 7.6 GiB |
| Power | Laptop on mains power. Thermal and turbo effects are not controlled |

## Single bond (`SingleBondBenchmark`)

The benchmark uses `Mode.SampleTime`, 1 fork, 3 × 2 s warm-up and 5 × 2 s measurement. It runs on one thread with a warm JIT. Settlement is 2026-12-04.

Each operation returns the full `PricingResult`:
- price, accrued and per-100 fields;
- Macaulay and modified duration, convexity and DV01;
- effective duration and convexity, which cost two extra full repricings at ±1bp.

Yield-from-price also runs the Newton solve.

| Bond | Operation | Mean | p50 | p99 | p99.9 | Throughput (1 thread) |
|---|---|---|---|---|---|---|
| Generic 10y semi-annual, 30U/360 (17 remaining flows) | price from yield | 186 µs | 180 µs | 293 µs | 1.00 ms | ~5,400 /s |
| Generic 10y semi-annual | yield from price | 567 µs | 558 µs | 932 µs | 1.38 ms | ~1,760 /s |
| Indian corporate 10y annual, ACT/ACT SEBI, NSE (9 remaining flows) | price from yield | 172 µs | 165 µs | 311 µs | 0.90 ms | ~5,800 /s |
| Indian corporate 10y annual | yield from price | 590 µs | 572 µs | 1.06 ms | 1.52 ms | ~1,700 /s |
| Monthly 30y, EOM (338 remaining flows) | price from yield | 2.20 ms | 2.11 ms | 3.60 ms | 5.78 ms | ~450 /s |
| Monthly 30y, EOM | yield from price | 4.91 ms | 4.79 ms | 6.88 ms | 11.6 ms | ~200 /s |

Each figure is about two operations at 34 significant digits for every cash flow. Cost scales with the number of flows. A regular period costs one `BigDecimal` multiplication; only the fractional first period calls `exp`.

## 100,000-bond batch (`BatchBenchmark`)

The benchmark uses `Mode.SingleShotTime`, 1 fork, 1 warm-up and 3 measured runs, with a 2 GB heap.

The input is the stress generator's output: 100,000 requests over 2,000 distinct bonds, seed 20261206. The mix is:
- 40% Indian-preset bonds;
- every frequency and day count;
- stubs, EOM and ex-coupon bonds;
- a 50/50 split of price and yield requests;
- 10% `ACTUAL_PAYMENT` discounting.

Requests are parsed and mapped before timing starts, so only pricing is measured. Each iteration starts with a fresh, empty cache.

| Execution | Schedule cache | Iterations (s) | Mean | Throughput |
|---|---|---|---|---|
| Parallel (24 threads) | on | 10.84, 10.84, 10.83 | **10.8 s** | **9,230 bonds/s** |
| Parallel (24 threads) | off | 16.20, 19.33, 18.96 | 18.2 s | 5,510 bonds/s |
| Sequential | on | 109.4, 108.9, 107.4 | 108.5 s | 920 bonds/s |
| Sequential | off | 115.8, 114.7, 91.6 | 107.4 s | 930 bonds/s |

JMH reports very wide errors for the uncached rows (±31 s and ±249 s). That is the 99.9% confidence interval for n = 3, about 18 × the standard deviation (t₀.₉₉₉₅,₂ / √3). One outlier iteration in each row drives it. The raw iterations are shown above.

**Parallel speedup: 10.0×** (108.5 s → 10.8 s, both cached). On this hybrid CPU, 8 performance cores with hyper-threading and 8 efficiency cores, ten times is close to the practical ceiling for CPU-bound work. The pool is sized to the 24 hardware threads.

**Cache speedup: 1.68× in parallel** (18.2 s → 10.8 s). **Sequentially it is within noise** (108.5 s vs 107.4 s, with the uncached spread wider than the difference).
- Building a schedule is cheap next to pricing it, so on one thread removing it barely shows.
- On 24 threads, the uncached run also allocates every schedule 50 times over, about 98,000 redundant builds. Those builds compete for allocation bandwidth and G1 time across all cores. The cache removes that pressure, which is where its benefit appears.
- The cache hit rate was 98% (98,000 hits, 2,000 misses).

## End-to-end CLI stress run (100,000 bonds)

```bash
java -jar target/bond-pricing-engine-0.1.0.jar --spring.profiles.active=cli --generate=100000 --output=data/stress-bonds.csv
java -Xmx1g -jar target/bond-pricing-engine-0.1.0.jar --spring.profiles.active=cli --input=data/stress-bonds.csv --output-dir=out/stress
```

| | |
|---|---|
| Bonds | **100,000 OK, 0 failed.** The first run had 3 `invalid-bond-terms` failures: `ACTUAL_PAYMENT` requests whose next cash flow was rolled onto settlement. That was an engine bug, fixed in `AI_AUDIT_LOG.md` C13. Those three now price as ex-coupon trades |
| End to end (read CSV, price, write 55 MB CSV and 90 MB JSON) | **15.4 s, 6,508 bonds/s** |
| Pricing only, 24 threads | 13.5 s, 7,431 bonds/s |
| Per-bond latency | **p50 1.60 ms, p99 26.3 ms**, max 401 ms |
| Schedule cache | 98,000 hits, 2,000 misses |
| Heap | 1 GB is enough, because input and output are streamed in chunks of 10,000 |

These figures are from the rerun at commit `73ea90f`, after all QuantLib parity fixes (C14, C15, C17). Earlier runs measured 14.8 s, p50 1.53 ms and p99 26.1 ms at `1624a09`, and 14.9 s, p50 1.56 ms and p99 24.5 ms at `e39acf6`. The fixes did not change performance beyond run-to-run noise.

This throughput is lower than JMH's 9,230 bonds/s because the CLI run starts with a cold JVM and includes I/O. The first 2,000 bonds have p50 5.9 ms and p99 269 ms while the JIT warms up; after row 20,000, p50 is 1.58 ms and p99 23.1 ms. Per-bond latency is measured while 24 threads share the cores, so it is higher than the single-thread JMH figures.

Latency by slice, from `out/stress/results.csv`:

| Slice | Count | p50 | p99 |
|---|---|---|---|
| PRICE | 50,077 | 0.81 ms | 15.5 ms |
| YIELD | 49,923 | 2.35 ms | 32.1 ms |
| MONTHLY frequency | 15,309 | 4.32 ms | 50.4 ms |
| SCHEDULED discounting | 90,158 | 1.56 ms | 24.2 ms |
| ACTUAL_PAYMENT discounting | 9,842 | 2.09 ms | 47.9 ms |

### Before and after the ACTUAL_PAYMENT fix (`AI_AUDIT_LOG.md` C3)

| | Before | After |
|---|---|---|
| End to end | 24.8 s | 14.8 s |
| p99 overall | 42.6 ms | 25.6 ms |
| ACTUAL_PAYMENT p50 vs SCHEDULED p50 | 5.73 ms vs 0.84 ms (6.9×) | 2.01 ms vs 1.51 ms (1.3×) |
| ACTUAL_PAYMENT p99 | 130 ms | 47 ms |

Absolute p50 values from different runs on this laptop are not directly comparable, because background load and thermal state differ between runs. The within-run ratio is the reliable measure of the fix.

## Docker

Two cold builds were made on this machine, with no build cache and no Maven repository. The network conditions differed:
- **Run 1 (Phase 3):** about 0.5 MB/s, measured from the 196 MB Maven image pull. This run started fully cold, without base images.
- **Run 2 (Phase 5, after the UI stage was added):** about 0.2 MB/s, inferred from the same `go-offline` download taking 318 s instead of 136 s. The base images were already present, so they were not pulled again.

| Step | Run 1 (about 0.5 MB/s) | Run 2 (about 0.2 MB/s) |
|---|---|---|
| Pull `maven:3.9.16-eclipse-temurin-21-alpine` (196 MB compressed) | 411 s | not repeated |
| Pull `eclipse-temurin:21.0.13.1_2-jre-alpine` | 77 s | not repeated |
| `docker build --no-cache`, base images present | **175 s** | **395 s** |
| &nbsp;&nbsp;`mvn dependency:go-offline` layer (network) | 136 s | 318 s |
| &nbsp;&nbsp;`mvn clean verify`: compile, tests, package | 34 s | 71 s (365 tests) |
| `docker run` on the 50-bond sample | **3 s** | not timed |
| **Build + run, base images present** | **178 s** | not timed |
| **Fully cold, pulls included** | **666 s** | not measured |
| Fully cold on a 10 MB/s link | about 60–90 s (**estimate, not measured**) | |
| Rebuild after a source change | 33 s | 42 s (median of 4, from the A/B below) |

Run 1 was made before Phase 4 added tests, so its suite was smaller. Run 2 ran 365 tests. The suite has since grown to 370 (`AI_AUDIT_LOG.md` C20 and C21).

The 50-bond sample in the container: 287 ms end to end, p50 24 ms and p99 183 ms. That is entirely cold-JVM time, because 50 bonds is too few to warm the JIT.

The first Dockerfile took 505 s to build on the same connection. `AI_AUDIT_LOG.md` C12 explains the redesign.

### Effect of the optional web UI on build time

The UI (`README.md`, Web UI) is built only with `-Pui` or `--build-arg UI=on`.

| Default build, UI off | Time |
|---|---|
| New steps: `ui-off` (`FROM scratch`, `WORKDIR /ui/dist`) and `COPY --from=ui` | 0.0 s each |
| Node image pulled or `npm` run | never: no `ui-on` step appears in the build log |
| A/B, old vs new Dockerfile, dependency layer cached, test layer invalidated (4 runs each) | old 43.4 / 41.1 / 41.8 / 41.0 s (median 41.5 s); new 42.3 / 39.8 / 96.6 / 42.4 s (median 42.3 s; the 96.6 s run is an outlier) |
| `docker build --no-cache`, base images present | 395 s: run 2 in the table above, on the slower link of about 0.2 MB/s |

Building on the host, without tests:

| `./mvnw clean package -DskipTests` | Time |
|---|---|
| Default | 9.1 s |
| `-Pui`, cold (downloads Node 24.23.0, then `npm ci` of 24 packages) | 83 s (+74 s) |
| `-Pui`, warm | 11.8 s (+2.7 s) |

UI image, `--build-arg UI=on`:

| Step | Time |
|---|---|
| Pull `node:24.23.0-alpine` | 121 s |
| `npm ci` | 45 s |
| `npm run build` (`tsc --noEmit`, then the Vite build: 233 kB of JS, 73 kB gzipped) | 1.8 s |
| Whole image build, Node image present, dependency layer cached | 90 s |

A cold `-Pui` or `UI=on` build adds more than the roughly 30 s the default build could absorb. That is why the UI is opt-in.

## Verified against QuantLib

`QuantLibParityTest` runs in every `./mvnw verify`. It compares 500 bonds with QuantLib 1.44, from `tests/resources/quantlib/reference.csv`. To regenerate that file:

```bash
python -m venv .venv && .venv/bin/pip install -r tools/quantlib/requirements.txt
.venv/bin/python tools/quantlib/generate_reference.py --count 500 --seed 20261206
```

| | |
|---|---|
| QuantLib | 1.44 (Python wheel), `FixedRateBond`, `BondFunctions` |
| Bonds | 500, seed 20261206: every frequency; 30U/360, 30E/360, ACT/360, ACT/365F, ACT/ACT ICMA; short and long, first and last stubs; EOM; 5% zero-coupon; 1 month to 30 years; yields −1% to 30%; settlement uniform between issue and the last accrual date |
| Shared conventions | Compounded at the coupon frequency, unadjusted dates on a weekends-only calendar, no ex-coupon period, compounding in the final period. The yield day counter is `ActualActual(ISMA)` for ACT bonds and the bond's own 30/360 variant for 30/360 bonds |
| Yield from price | My solver is given QuantLib's clean price and compared with QuantLib's `bondYield` at accuracy 1e-15 |

| Metric | Tolerance | 478 bonds compared directly (max / mean / worst) | 13 bonds, 30/360 whole periods (max / mean) | 9 bonds, ICMA notional periods (max / mean) |
|---|---|---|---|---|
| Clean price per 100 | 1e-8 absolute | 3.77e-12 / 1.43e-13 / Q162 | 9.42e-13 / 1.99e-13 | 1.85e-13 / 4.85e-14 |
| Dirty price per 100 | 1e-8 absolute | 3.82e-12 / 1.43e-13 / Q162 | 9.42e-13 / 1.98e-13 | 1.95e-13 / 4.63e-14 |
| Accrued per 100 | 1e-8 absolute | 1.16e-14 / 5.19e-15 / Q314 | 1.00e-14 / 5.18e-15 | 1.06e-14 / 5.93e-15 |
| Yield from clean price | 1e-10 absolute | 4.46e-15 / 3.68e-16 / Q134 | 2.73e-15 / 6.34e-16 | 1.34e-15 / 3.12e-16 |
| Modified duration | 1e-8 relative | 8.25e-15 / 6.13e-16 / Q293 | 7.73e-15 / 1.12e-15 | 6.22e-16 / 2.80e-16 |
| Convexity | 1e-8 relative | 1.19e-14 / 9.00e-16 / Q006 | 1.07e-14 / 1.59e-15 | 9.26e-16 / 4.62e-16 |

All residuals are at double-precision level, and they come from QuantLib's side. This engine computes in 34-digit decimal.

**Aligned conventions.** Twenty-two bonds use a convention on which QuantLib and this engine disagree. The generator flags a row only when the aligned value differs from plain QuantLib by more than 1e-9, and asserts it against the aligned value at the same tolerance. QuantLib's own day counters compute both aligned references:

| Flag | Bonds | QuantLib | This engine (and the reference standard) | Aligned reference |
|---|---|---|---|---|
| `THIRTY_360_WHOLE_PERIODS` | 13 | Discounts on 30/360 year fractions: 31 Aug → 28 Feb = 178/180 of a period | Every regular period is exactly one (SIFMA, Excel `PRICE`); stubs are 30/360 days × f/360 | QuantLib cash flows and accrued, regular periods counted as one, stubs from QuantLib's 30/360 day counter |
| `ICMA_NOTIONAL_PERIODS` | 9 | `ActualActual(ISMA)` rolls the notional period after a long final stub as `refEnd + n months`, dropping the cycle day | Notional periods follow the coupon cycle (ICMA Rule 251) | QuantLib `ActualActual(ISMA)` on each cycle notional period; ACT/ACT ICMA long stubs split at the cycle date |

Against plain QuantLib, the same 22 bonds differ by at most 0.466 per 100 in clean price (Q048, a 30U/360 quarterly end-of-month bond with 16 years of February periods), 3.0e-3 in yield, 5.0e-3 in modified duration and 9.8e-3 in convexity. `target/quantlib-parity.txt` reports these raw deviations next to the asserted ones, and `target/quantlib-parity-details.csv` gives them per bond.

**Bugs found.** On the first run, 100 of the 500 bonds were outside tolerance. The comparison found two engine bugs, both now fixed and pinned by `DiscountScheduleTest`:
- settlement inside a long stub was interpolated linearly across the whole stub (`AI_AUDIT_LOG.md` C14);
- 30/360 stubs were measured in actual days (C15).

C16 records the harness mistakes made on the way.
