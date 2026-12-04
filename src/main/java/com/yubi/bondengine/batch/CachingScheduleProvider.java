package com.yubi.bondengine.batch;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.schedule.ScheduleProvider;

import java.util.List;
import java.util.Objects;

public final class CachingScheduleProvider implements ScheduleProvider {

    private final ScheduleProvider delegate;
    private final Cache<ScheduleKey, List<CashFlow>> cache;
    private final long maximumSize;

    public CachingScheduleProvider(ScheduleProvider delegate, long maximumSize) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        if (maximumSize < 1) {
            throw new IllegalArgumentException("Cache size must be positive: " + maximumSize);
        }
        this.maximumSize = maximumSize;
        this.cache = Caffeine.newBuilder()
                .maximumSize(maximumSize)
                .executor(Runnable::run)
                .recordStats()
                .build();
    }

    @Override
    public List<CashFlow> scheduleFor(Bond bond) {
        Objects.requireNonNull(bond, "bond");
        return cache.get(ScheduleKey.of(bond), key -> List.copyOf(delegate.scheduleFor(bond)));
    }

    public long maximumSize() {
        return maximumSize;
    }

    public long estimatedSize() {
        cache.cleanUp();
        return cache.estimatedSize();
    }

    public CacheStats stats() {
        return cache.stats();
    }

    public void invalidateAll() {
        cache.invalidateAll();
    }
}
