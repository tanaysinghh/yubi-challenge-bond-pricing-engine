package com.yubi.bondengine.batch;

import java.util.Objects;

public record BatchOutcome<R>(int index, R value, RuntimeException error, long latencyNanos) {

    public BatchOutcome {
        if ((value == null) == (error == null)) {
            throw new IllegalArgumentException("An outcome holds exactly one of a value or an error");
        }
    }

    static <R> BatchOutcome<R> success(int index, R value, long latencyNanos) {
        return new BatchOutcome<>(index, Objects.requireNonNull(value, "value"), null, latencyNanos);
    }

    static <R> BatchOutcome<R> failure(int index, RuntimeException error, long latencyNanos) {
        return new BatchOutcome<>(index, null, Objects.requireNonNull(error, "error"), latencyNanos);
    }

    public boolean succeeded() {
        return error == null;
    }
}
