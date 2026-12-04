package com.yubi.bondengine.bench;

import com.yubi.bondengine.api.JsonSupport;
import com.yubi.bondengine.api.RequestMapper;
import com.yubi.bondengine.batch.BatchPricingEngine;
import com.yubi.bondengine.batch.BatchRun;
import com.yubi.bondengine.batch.CachingScheduleProvider;
import com.yubi.bondengine.batch.PricingRequest;
import com.yubi.bondengine.batch.RequestPricer;
import com.yubi.bondengine.cli.BatchInput;
import com.yubi.bondengine.cli.InputItem;
import com.yubi.bondengine.cli.StressDataGenerator;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import com.yubi.bondengine.schedule.ScheduleProvider;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.SingleShotTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 1)
@Measurement(iterations = 3)
@Fork(value = 1, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class BatchBenchmark {

    @Param({"100000"})
    public int size;

    @Param({"true", "false"})
    public boolean scheduleCache;

    @Param({"PARALLEL", "SEQUENTIAL"})
    public String execution;

    private List<PricingRequest> requests;
    private BatchPricingEngine engine;
    private RequestPricer pricer;

    @Setup(Level.Trial)
    public void loadRequests() throws IOException {
        Path file = Files.createTempFile("stress-bonds", ".csv");
        StressDataGenerator.generate(file, size, 2_000, 20261206L);
        RequestMapper mapper = new RequestMapper();
        requests = new ArrayList<>(size);
        try (BatchInput input = BatchInput.open(file, JsonSupport.objectMapper())) {
            List<InputItem> chunk;
            while (!(chunk = input.next(10_000)).isEmpty()) {
                for (InputItem item : chunk) {
                    try {
                        requests.add(mapper.toRequest(item.resolve()));
                    } catch (RuntimeException invalid) {
                        continue;
                    }
                }
            }
        } finally {
            Files.deleteIfExists(file);
        }
        engine = BatchPricingEngine.sizedToCores();
    }

    @Setup(Level.Iteration)
    public void freshCache() {
        ScheduleProvider schedules = scheduleCache
                ? new CachingScheduleProvider(new CashFlowScheduleGenerator(), 50_000)
                : new CashFlowScheduleGenerator();
        pricer = new RequestPricer(schedules);
    }

    @TearDown(Level.Trial)
    public void stop() {
        engine.close();
    }

    @Benchmark
    public BatchRun<PricingResult> priceBatch() {
        return "PARALLEL".equals(execution)
                ? engine.parallel(requests, pricer::price)
                : engine.sequential(requests, pricer::price);
    }
}
