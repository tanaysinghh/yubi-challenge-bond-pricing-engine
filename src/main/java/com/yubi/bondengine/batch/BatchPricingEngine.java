package com.yubi.bondengine.batch;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;

public final class BatchPricingEngine implements AutoCloseable {

    private final int parallelism;
    private final ThreadPoolExecutor executor;

    public BatchPricingEngine(int parallelism, int queueCapacity) {
        if (parallelism < 1 || queueCapacity < 1) {
            throw new IllegalArgumentException("Parallelism and queue capacity must be positive");
        }
        this.parallelism = parallelism;
        this.executor = new ThreadPoolExecutor(parallelism, parallelism, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                Thread.ofPlatform().name("pricing-", 1).daemon(true).factory(),
                new ThreadPoolExecutor.CallerRunsPolicy());
    }

    public static BatchPricingEngine sizedToCores() {
        int cores = Runtime.getRuntime().availableProcessors();
        return new BatchPricingEngine(cores, cores * 64);
    }

    public int parallelism() {
        return parallelism;
    }

    public <I, R> BatchRun<R> sequential(List<I> inputs, Function<? super I, ? extends R> work) {
        Objects.requireNonNull(inputs, "inputs");
        Objects.requireNonNull(work, "work");
        long start = System.nanoTime();
        List<BatchOutcome<R>> outcomes = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            outcomes.add(execute(i, inputs.get(i), work));
        }
        return new BatchRun<>(outcomes, System.nanoTime() - start, 1);
    }

    public <I, R> BatchRun<R> parallel(List<I> inputs, Function<? super I, ? extends R> work) {
        Objects.requireNonNull(inputs, "inputs");
        Objects.requireNonNull(work, "work");
        int workers = Math.min(parallelism, inputs.size());
        if (workers <= 1) {
            return sequential(inputs, work);
        }
        long start = System.nanoTime();
        AtomicReferenceArray<BatchOutcome<R>> outcomes = new AtomicReferenceArray<>(inputs.size());
        AtomicInteger cursor = new AtomicInteger();
        AtomicBoolean cancelled = new AtomicBoolean();
        Runnable worker = () -> {
            for (int i = cursor.getAndIncrement(); i < outcomes.length() && !cancelled.get();
                 i = cursor.getAndIncrement()) {
                outcomes.set(i, execute(i, inputs.get(i), work));
            }
        };
        List<Future<?>> futures = new ArrayList<>(workers);
        try {
            for (int w = 0; w < workers; w++) {
                futures.add(executor.submit(worker));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } catch (InterruptedException interrupted) {
            cancelled.set(true);
            futures.forEach(future -> future.cancel(true));
            Thread.currentThread().interrupt();
            throw new CancellationException("Batch interrupted");
        } catch (ExecutionException failed) {
            cancelled.set(true);
            throw new IllegalStateException("Batch worker failed", failed.getCause());
        }
        List<BatchOutcome<R>> ordered = new ArrayList<>(outcomes.length());
        for (int i = 0; i < outcomes.length(); i++) {
            ordered.add(outcomes.get(i));
        }
        return new BatchRun<>(ordered, System.nanoTime() - start, workers);
    }

    private static <I, R> BatchOutcome<R> execute(int index, I input, Function<? super I, ? extends R> work) {
        long start = System.nanoTime();
        try {
            R value = work.apply(input);
            return BatchOutcome.success(index, value, System.nanoTime() - start);
        } catch (RuntimeException failure) {
            return BatchOutcome.failure(index, failure, System.nanoTime() - start);
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
