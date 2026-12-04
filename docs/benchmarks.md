# Benchmarks

All figures were measured on 2026-12-04 at commit `c956d45` plus the bench profile. Run them yourself with `make bench`, or `./mvnw -B verify -Pbench`. Raw JMH output is written to `target/jmh-results.json`.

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
| End to end (read CSV, price, write 55 MB CSV and 90 MB JSON) | **14.8 s, 6,760 bonds/s** |
| Pricing only, 24 threads | 13.1 s, 7,657 bonds/s |
| Per-bond latency | **p50 1.53 ms, p99 26.1 ms**, max 389 ms |
| Schedule cache | 98,000 hits, 2,000 misses |
| Heap | 1 GB is enough, because input and output are streamed in chunks of 10,000 |

This throughput is lower than JMH's 9,230 bonds/s because the CLI run starts with a cold JVM and includes I/O. The first 2,000 bonds have p50 4.7 ms and p99 228 ms while the JIT warms up; after row 20,000, p50 is 1.52 ms and p99 22.9 ms. Per-bond latency is measured while 24 threads share the cores, so it is higher than the single-thread JMH figures.

Latency by slice, from `out/stress/results.csv`:

| Slice | Count | p50 | p99 |
|---|---|---|---|
| PRICE | 50,077 | 0.79 ms | 15.1 ms |
| YIELD | 49,923 | 2.28 ms | 32.5 ms |
| MONTHLY frequency | 15,309 | 4.12 ms | 47.9 ms |
| SCHEDULED discounting | 90,158 | 1.50 ms | 23.9 ms |
| ACTUAL_PAYMENT discounting | 9,842 | 2.01 ms | 47.2 ms |

### Before and after the ACTUAL_PAYMENT fix (`AI_AUDIT_LOG.md` C3)

| | Before | After |
|---|---|---|
| End to end | 24.8 s | 14.8 s |
| p99 overall | 42.6 ms | 25.6 ms |
| ACTUAL_PAYMENT p50 vs SCHEDULED p50 | 5.73 ms vs 0.84 ms (6.9×) | 2.01 ms vs 1.51 ms (1.3×) |
| ACTUAL_PAYMENT p99 | 130 ms | 47 ms |

Absolute p50 values from different runs on this laptop are not directly comparable, because background load and thermal state differ between runs. The within-run ratio is the reliable measure of the fix.

## Docker

The image was built fully cold: no base images, no build cache, no Maven repository. The connection was about 0.5 MB/s.

| Step | Time |
|---|---|
| Pull `maven:3.9.16-eclipse-temurin-21-alpine` (196 MB compressed) | 411 s |
| Pull `eclipse-temurin:21.0.13.1_2-jre-alpine` | 77 s |
| `docker build --no-cache`, base images present | **175 s** |
| &nbsp;&nbsp;`mvn dependency:go-offline` layer (network) | 136 s |
| &nbsp;&nbsp;`mvn clean verify`: compile, 348 tests, package | 34 s |
| `docker run` on the 50-bond sample | **3 s** |
| **Build + run, base images present** | **178 s** |
| **Fully cold, pulls included** | **666 s** |
| Fully cold on a 10 MB/s link | about 60–90 s (**estimate, not measured**) |
| Rebuild after a source change | 33 s |

The 50-bond sample in the container: 287 ms end to end, p50 24 ms and p99 183 ms. That is entirely cold-JVM time, because 50 bonds is too few to warm the JIT.

The first Dockerfile took 505 s to build on the same connection. `AI_AUDIT_LOG.md` C12 explains the redesign.
