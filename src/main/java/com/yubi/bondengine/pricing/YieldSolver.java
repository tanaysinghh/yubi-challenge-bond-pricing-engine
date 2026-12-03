package com.yubi.bondengine.pricing;

import com.yubi.bondengine.numeric.Precision;

import java.math.BigDecimal;
import java.util.Objects;

public final class YieldSolver {

    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal DOMAIN_MARGIN = new BigDecimal("0.99");

    private final BigDecimal tolerance;
    private final int maxIterations;

    public YieldSolver() {
        this(Precision.YIELD_TOLERANCE, Precision.MAX_SOLVER_ITERATIONS);
    }

    public YieldSolver(BigDecimal tolerance, int maxIterations) {
        this.tolerance = Objects.requireNonNull(tolerance, "tolerance");
        if (tolerance.signum() <= 0 || maxIterations < 1) {
            throw new IllegalArgumentException("Tolerance and iteration limit must be positive");
        }
        this.maxIterations = maxIterations;
    }

    public YieldSolution solve(PriceFunction function, BigDecimal targetPrice, BigDecimal initialGuess) {
        Objects.requireNonNull(function, "function");
        Objects.requireNonNull(targetPrice, "targetPrice");
        Objects.requireNonNull(initialGuess, "initialGuess");
        if (targetPrice.signum() <= 0) {
            throw new YieldNotFoundException("No yield exists for a non-positive price: " + targetPrice);
        }
        BigDecimal lower = Precision.MIN_YIELD.max(Precision.multiply(function.minimumYield(), DOMAIN_MARGIN));
        BigDecimal upper = Precision.MAX_YIELD;
        BigDecimal priceAtLower = function.price(lower);
        BigDecimal priceAtUpper = function.price(upper);
        if (targetPrice.compareTo(priceAtLower) > 0 || targetPrice.compareTo(priceAtUpper) < 0) {
            throw new YieldNotFoundException("Price " + targetPrice + " is outside the attainable range ["
                    + priceAtUpper + ", " + priceAtLower + "] for yields in [" + lower + ", " + upper + "]");
        }

        BigDecimal low = lower;
        BigDecimal high = upper;
        BigDecimal yield = strictlyInside(initialGuess, low, high) ? initialGuess : midpoint(low, high);
        int newtonSteps = 0;
        int bisectionSteps = 0;
        for (int iteration = 1; iteration <= maxIterations; iteration++) {
            PriceSensitivity sensitivity = function.evaluate(yield);
            BigDecimal error = Precision.subtract(sensitivity.price(), targetPrice);
            if (error.signum() == 0) {
                return new YieldSolution(yield, iteration, newtonSteps, bisectionSteps);
            }
            if (error.signum() > 0) {
                low = yield;
            } else {
                high = yield;
            }
            BigDecimal next = newtonStep(yield, error, sensitivity.firstDerivative());
            if (next == null || !strictlyInside(next, low, high)) {
                next = midpoint(low, high);
                bisectionSteps++;
            } else {
                newtonSteps++;
            }
            if (Precision.subtract(next, yield).abs().compareTo(tolerance) <= 0) {
                return new YieldSolution(next, iteration, newtonSteps, bisectionSteps);
            }
            yield = next;
        }
        throw new YieldNotFoundException("Yield solver did not converge within " + maxIterations
                + " iterations; last bracket [" + low + ", " + high + "]");
    }

    private static BigDecimal newtonStep(BigDecimal yield, BigDecimal error, BigDecimal derivative) {
        if (derivative.signum() == 0) {
            return null;
        }
        return Precision.subtract(yield, Precision.divide(error, derivative));
    }

    private static boolean strictlyInside(BigDecimal value, BigDecimal low, BigDecimal high) {
        return value.compareTo(low) > 0 && value.compareTo(high) < 0;
    }

    private static BigDecimal midpoint(BigDecimal low, BigDecimal high) {
        return Precision.divide(Precision.add(low, high), TWO);
    }
}
