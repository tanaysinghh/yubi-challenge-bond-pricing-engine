package com.yubi.bondengine.batch;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public record BatchRun<R>(List<BatchOutcome<R>> outcomes, long wallNanos, int parallelism) {

    public BatchRun {
        outcomes = List.copyOf(Objects.requireNonNull(outcomes, "outcomes"));
    }

    public int count() {
        return outcomes.size();
    }

    public long succeeded() {
        return outcomes.stream().filter(BatchOutcome::succeeded).count();
    }

    public long failed() {
        return count() - succeeded();
    }

    public long[] sortedLatencies() {
        long[] latencies = outcomes.stream().mapToLong(BatchOutcome::latencyNanos).toArray();
        Arrays.sort(latencies);
        return latencies;
    }

    public static long percentile(long[] sorted, double percentile) {
        if (sorted.length == 0) {
            return 0;
        }
        int rank = (int) Math.ceil(percentile / 100.0 * sorted.length);
        return sorted[Math.clamp(rank - 1, 0, sorted.length - 1)];
    }
}
