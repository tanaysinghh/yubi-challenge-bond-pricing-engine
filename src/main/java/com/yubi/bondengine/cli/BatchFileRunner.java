package com.yubi.bondengine.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.yubi.bondengine.api.ApiProblems;
import com.yubi.bondengine.api.PricingService;
import com.yubi.bondengine.api.dto.BatchItemResultDto;
import com.yubi.bondengine.api.dto.PricingResponseDto;
import com.yubi.bondengine.batch.BatchOutcome;
import com.yubi.bondengine.batch.BatchRun;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class BatchFileRunner {

    public static final int DEFAULT_CHUNK_SIZE = 10_000;
    public static final String CSV_RESULTS = "results.csv";
    public static final String JSON_RESULTS = "results.json";

    private final PricingService service;
    private final ObjectMapper json;
    private final Supplier<CacheStats> cacheStats;
    private final int parallelism;

    public BatchFileRunner(PricingService service, ObjectMapper json, Supplier<CacheStats> cacheStats,
                           int parallelism) {
        this.service = Objects.requireNonNull(service, "service");
        this.json = Objects.requireNonNull(json, "json");
        this.cacheStats = Objects.requireNonNull(cacheStats, "cacheStats");
        this.parallelism = parallelism;
    }

    public RunSummary run(Path input, Path outputDirectory, int chunkSize) throws IOException {
        if (chunkSize < 1) {
            throw new IllegalArgumentException("Chunk size must be positive: " + chunkSize);
        }
        long start = System.nanoTime();
        CacheStats statsBefore = cacheStats.get();
        Files.createDirectories(outputDirectory);
        Path csvPath = outputDirectory.resolve(CSV_RESULTS);
        Path jsonPath = outputDirectory.resolve(JSON_RESULTS);
        long[] latencies = new long[1024];
        long count = 0;
        long succeeded = 0;
        long pricingNanos = 0;
        try (BatchInput items = BatchInput.open(input, json);
             ResultCsvWriter csv = new ResultCsvWriter(csvPath);
             ResultJsonWriter jsonOut = new ResultJsonWriter(jsonPath, json, input.toString())) {
            List<InputItem> chunk;
            while (!(chunk = items.next(chunkSize)).isEmpty()) {
                BatchRun<PricingResponseDto> run = service.run(chunk, InputItem::resolve);
                pricingNanos += run.wallNanos();
                for (BatchOutcome<PricingResponseDto> outcome : run.outcomes()) {
                    int index = Math.toIntExact(count);
                    BatchItemResultDto result = toResult(index, chunk.get(outcome.index()).id(), outcome);
                    csv.write(result, outcome.latencyNanos());
                    jsonOut.write(result);
                    if (latencies.length == count) {
                        latencies = Arrays.copyOf(latencies, latencies.length * 2);
                    }
                    latencies[index] = outcome.latencyNanos();
                    count++;
                    if (outcome.succeeded()) {
                        succeeded++;
                    }
                }
            }
            long[] sorted = Arrays.copyOf(latencies, Math.toIntExact(count));
            Arrays.sort(sorted);
            CacheStats cache = cacheStats.get().minus(statsBefore);
            long totalNanos = System.nanoTime() - start;
            RunSummary summary = new RunSummary(
                    input.toString(),
                    count,
                    succeeded,
                    count - succeeded,
                    TimeUnit.NANOSECONDS.toMillis(totalNanos),
                    TimeUnit.NANOSECONDS.toMillis(pricingNanos),
                    perSecond(count, totalNanos),
                    perSecond(count, pricingNanos),
                    millis(BatchRun.percentile(sorted, 50)),
                    millis(BatchRun.percentile(sorted, 99)),
                    millis(sorted.length == 0 ? 0 : sorted[sorted.length - 1]),
                    parallelism,
                    cache.hitCount(),
                    cache.missCount(),
                    List.of(csvPath.toString(), jsonPath.toString()));
            jsonOut.finish(summary);
            return summary;
        }
    }

    private static BatchItemResultDto toResult(int index, String id, BatchOutcome<PricingResponseDto> outcome) {
        return outcome.succeeded()
                ? new BatchItemResultDto(index, id, BatchItemResultDto.Status.OK, outcome.value(), null)
                : new BatchItemResultDto(index, id, BatchItemResultDto.Status.ERROR, null,
                        ApiProblems.classify(outcome.error()));
    }

    private static long perSecond(long count, long nanos) {
        return nanos == 0 ? 0 : Math.round(count * 1e9 / nanos);
    }

    private static double millis(long nanos) {
        return nanos / 1e6;
    }
}
