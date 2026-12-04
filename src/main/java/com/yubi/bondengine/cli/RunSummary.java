package com.yubi.bondengine.cli;

import java.util.List;
import java.util.Locale;

public record RunSummary(
        String input,
        long count,
        long succeeded,
        long failed,
        long totalMillis,
        long pricingMillis,
        long throughputPerSecond,
        long pricingThroughputPerSecond,
        double p50Millis,
        double p99Millis,
        double maxMillis,
        int parallelism,
        long cacheHits,
        long cacheMisses,
        List<String> outputs) {

    public String format() {
        return String.format(Locale.ROOT, """
                Bond pricing batch complete
                  input           %s
                  bonds           %,d  (%,d ok, %,d failed)
                  total time      %,d ms end to end  (pricing %,d ms on %d threads)
                  throughput      %,d bonds/s end to end, %,d bonds/s pricing
                  latency/bond    p50 %.3f ms   p99 %.3f ms   max %.3f ms
                  schedule cache  %,d hits, %,d misses
                  results         %s
                """, input, count, succeeded, failed, totalMillis, pricingMillis, parallelism,
                throughputPerSecond, pricingThroughputPerSecond, p50Millis, p99Millis, maxMillis,
                cacheHits, cacheMisses, String.join(", ", outputs));
    }
}
