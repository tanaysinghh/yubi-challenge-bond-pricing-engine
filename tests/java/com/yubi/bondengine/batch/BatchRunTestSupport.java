package com.yubi.bondengine.batch;

final class BatchRunTestSupport {

    private BatchRunTestSupport() {
    }

    static long burn(int iterations) {
        long accumulator = 17;
        for (int i = 0; i < iterations; i++) {
            accumulator = accumulator * 31 + i;
        }
        return accumulator;
    }
}
