package com.yubi.bondengine.batch;

import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BatchPricingEngineTest {

    private final BatchPricingEngine engine = new BatchPricingEngine(8, 64);

    @AfterEach
    void shutDown() {
        engine.close();
    }

    @Test
    void parallelRunPreservesInputOrder() {
        List<Integer> inputs = IntStream.range(0, 5_000).boxed().toList();

        BatchRun<Long> run = engine.parallel(inputs, i -> {
            long spin = 0;
            for (int k = 0; k < (i * 7919) % 2000; k++) {
                spin += k;
            }
            return (long) i * i + spin - spin;
        });

        assertThat(run.count()).isEqualTo(5_000);
        assertThat(run.parallelism()).isEqualTo(8);
        for (int i = 0; i < inputs.size(); i++) {
            BatchOutcome<Long> outcome = run.outcomes().get(i);
            assertThat(outcome.index()).isEqualTo(i);
            assertThat(outcome.value()).isEqualTo((long) i * i);
        }
    }

    @Test
    void oneFailingItemNeverFailsTheBatch() {
        List<Integer> inputs = IntStream.range(0, 1_000).boxed().toList();

        BatchRun<Integer> run = engine.parallel(inputs, i -> {
            if (i % 7 == 0) {
                throw new IllegalArgumentException("bad item " + i);
            }
            return i + 1;
        });

        assertThat(run.failed()).isEqualTo(143);
        assertThat(run.succeeded()).isEqualTo(857);
        assertThat(run.outcomes().get(14).error()).hasMessage("bad item 14");
        assertThat(run.outcomes().get(15).value()).isEqualTo(16);
    }

    @Test
    void workIsSpreadOverSeveralThreads() {
        Set<String> threads = ConcurrentHashMap.newKeySet();

        engine.parallel(IntStream.range(0, 2_000).boxed().toList(), i -> {
            threads.add(Thread.currentThread().getName());
            return BatchRunTestSupport.burn(20_000);
        });

        assertThat(threads.size()).isGreaterThan(1);
    }

    @Test
    void emptyAndSingleItemBatchesRunInline() {
        assertThat(engine.parallel(List.<Integer>of(), i -> i).count()).isZero();
        BatchRun<String> single = engine.parallel(List.of(1), i -> Thread.currentThread().getName());
        assertThat(single.outcomes().getFirst().value()).isEqualTo(Thread.currentThread().getName());
    }

    @Test
    void nullResultIsReportedAsAnItemFailure() {
        BatchRun<Object> run = engine.parallel(List.of(1, 2, 3), i -> i == 2 ? null : i);

        assertThat(run.failed()).isEqualTo(1);
        assertThat(run.outcomes().get(1).error()).isInstanceOf(NullPointerException.class);
    }

    @Test
    void parallelPricingMatchesSequentialPricingExactly() {
        RequestPricer pricer = new RequestPricer(new CashFlowScheduleGenerator());
        List<PricingRequest> requests = SampleRequests.requests(600, 120, 11);

        BatchRun<PricingResult> sequential = engine.sequential(requests, pricer::price);
        BatchRun<PricingResult> parallel = engine.parallel(requests, pricer::price);

        assertThat(sequential.failed()).isPositive();
        assertThat(sequential.succeeded()).isGreaterThan(400);
        for (int i = 0; i < requests.size(); i++) {
            BatchOutcome<PricingResult> expected = sequential.outcomes().get(i);
            BatchOutcome<PricingResult> actual = parallel.outcomes().get(i);
            assertThat(actual.value()).isEqualTo(expected.value());
            if (!expected.succeeded()) {
                assertThat(actual.error()).hasSameClassAs(expected.error()).hasMessage(expected.error().getMessage());
            }
        }
    }

    @Test
    void percentilesUseNearestRank() {
        long[] sorted = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};

        assertThat(BatchRun.percentile(sorted, 50)).isEqualTo(5);
        assertThat(BatchRun.percentile(sorted, 99)).isEqualTo(10);
        assertThat(BatchRun.percentile(sorted, 100)).isEqualTo(10);
        assertThat(BatchRun.percentile(new long[0], 50)).isZero();
    }

    @Test
    void rejectsNonPositiveSizing() {
        assertThatThrownBy(() -> new BatchPricingEngine(0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BatchPricingEngine(1, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
