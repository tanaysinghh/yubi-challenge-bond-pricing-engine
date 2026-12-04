package com.yubi.bondengine.batch;

import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class CachingScheduleProviderTest {

    private final CashFlowScheduleGenerator generator = new CashFlowScheduleGenerator();

    @Test
    void cachedPricingIsIdenticalToUncachedPricing() {
        RequestPricer uncached = new RequestPricer(generator);
        RequestPricer cached = new RequestPricer(new CachingScheduleProvider(generator, 1_000));
        List<PricingRequest> requests = SampleRequests.requests(400, 40, 23);

        for (PricingRequest request : requests) {
            PricingResult expected = priceOrNull(uncached, request);
            PricingResult first = priceOrNull(cached, request);
            PricingResult second = priceOrNull(cached, request);
            assertThat(first).isEqualTo(expected);
            assertThat(second).isEqualTo(expected);
        }
    }

    @Test
    void repeatedBondIsServedFromTheCache() {
        CachingScheduleProvider cache = new CachingScheduleProvider(generator, 100);
        Bond bond = SampleRequests.bonds(1, 5).getFirst();

        List<CashFlow> first = cache.scheduleFor(bond);
        List<CashFlow> second = cache.scheduleFor(bond);

        assertThat(second).isSameAs(first);
        assertThat(first).isEqualTo(generator.generate(bond));
        assertThat(cache.stats().hitCount()).isEqualTo(1);
        assertThat(cache.stats().missCount()).isEqualTo(1);
    }

    @Test
    void keyKeepsTheScaleOfEveryDecimalSoCachedOutputIsTextuallyIdentical() {
        CachingScheduleProvider cache = new CachingScheduleProvider(generator, 100);
        Bond.Builder terms = Bond.builder()
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2027, 1, 15));
        Bond plain = terms.faceValue("1000").couponRate("0.05").build();
        Bond padded = terms.faceValue("1000.00").couponRate("0.0500").build();

        List<CashFlow> plainFlows = cache.scheduleFor(plain);
        List<CashFlow> paddedFlows = cache.scheduleFor(padded);

        assertThat(ScheduleKey.of(plain)).isNotEqualTo(ScheduleKey.of(padded));
        assertThat(paddedFlows.getLast().principalAmount().toPlainString()).isEqualTo("1000.00");
        assertThat(plainFlows.getLast().principalAmount().toPlainString()).isEqualTo("1000");
        assertThat(cache.estimatedSize()).isEqualTo(2);
    }

    @Test
    void scheduleKeyIgnoresTermsThatDoNotShapeTheSchedule() {
        Bond.Builder terms = Bond.builder()
                .faceValue("1000")
                .couponRate("0.05")
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2027, 1, 15));

        Bond tPlusOne = terms.settlementLagDays(1).exCouponBusinessDays(0).build();
        Bond tPlusTwoExCoupon = terms.settlementLagDays(2).exCouponBusinessDays(5).build();

        assertThat(ScheduleKey.of(tPlusOne)).isEqualTo(ScheduleKey.of(tPlusTwoExCoupon));
        assertThat(ScheduleKey.of(tPlusOne)).isNotEqualTo(ScheduleKey.of(terms.couponRate("0.06").build()));
    }

    @Test
    void cacheStaysWithinItsBound() {
        CachingScheduleProvider cache = new CachingScheduleProvider(generator, 10);

        for (Bond bond : SampleRequests.bonds(200, 9)) {
            cache.scheduleFor(bond);
        }

        assertThat(cache.estimatedSize()).isLessThanOrEqualTo(10);
    }

    @Test
    void concurrentAccessReturnsCorrectSchedulesAndComputesEachKeyOnce() throws Exception {
        AtomicInteger computations = new AtomicInteger();
        CachingScheduleProvider cache = new CachingScheduleProvider(bond -> {
            computations.incrementAndGet();
            return generator.generate(bond);
        }, 1_000);
        List<Bond> bonds = SampleRequests.bonds(50, 31);
        List<List<CashFlow>> expected = bonds.stream().map(generator::generate).toList();
        int threads = 16;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                int offset = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    int mismatches = 0;
                    for (int i = 0; i < 2_000; i++) {
                        int b = (i + offset) % bonds.size();
                        if (!cache.scheduleFor(bonds.get(b)).equals(expected.get(b))) {
                            mismatches++;
                        }
                    }
                    return mismatches;
                }));
            }
            start.countDown();
            for (Future<Integer> future : futures) {
                assertThat(future.get()).isZero();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(computations.get()).isEqualTo(50);
        assertThat(cache.estimatedSize()).isEqualTo(50);
        assertThat(cache.stats().hitCount()).isEqualTo(threads * 2_000L - 50);
    }

    @Test
    void failedScheduleIsNotCached() {
        AtomicInteger calls = new AtomicInteger();
        CachingScheduleProvider cache = new CachingScheduleProvider(bond -> {
            calls.incrementAndGet();
            throw new IllegalStateException("boom");
        }, 10);
        Bond bond = SampleRequests.bonds(1, 3).getFirst();

        for (int i = 0; i < 2; i++) {
            try {
                cache.scheduleFor(bond);
            } catch (IllegalStateException expected) {
                assertThat(expected).hasMessage("boom");
            }
        }

        assertThat(calls.get()).isEqualTo(2);
        assertThat(cache.estimatedSize()).isZero();
    }

    private static PricingResult priceOrNull(RequestPricer pricer, PricingRequest request) {
        try {
            return pricer.price(request);
        } catch (RuntimeException failure) {
            return null;
        }
    }
}
