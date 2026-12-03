package com.yubi.bondengine.pricing;

import java.math.BigDecimal;
import java.util.Objects;

public record YieldSolution(BigDecimal yield, int iterations, int newtonSteps, int bisectionSteps) {

    public YieldSolution {
        Objects.requireNonNull(yield, "yield");
    }
}
