package com.yubi.bondengine.numeric;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class Precision {

    public static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_EVEN;
    public static final int SIGNIFICANT_DIGITS = 34;
    public static final MathContext MATH_CONTEXT = new MathContext(SIGNIFICANT_DIGITS, ROUNDING_MODE);

    public static final int INTERNAL_SIGNIFICANT_DIGITS = 50;
    public static final MathContext INTERNAL_MATH_CONTEXT =
            new MathContext(INTERNAL_SIGNIFICANT_DIGITS, ROUNDING_MODE);

    public static final BigDecimal YIELD_TOLERANCE = new BigDecimal("1e-20");
    public static final int MAX_SOLVER_ITERATIONS = 200;
    public static final BigDecimal MIN_YIELD = new BigDecimal("-0.99");
    public static final BigDecimal MAX_YIELD = BigDecimal.TEN;
    public static final BigDecimal ONE_BASIS_POINT = new BigDecimal("0.0001");

    private Precision() {
    }

    public static BigDecimal divide(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divide(denominator, MATH_CONTEXT);
    }

    public static BigDecimal ratio(long numerator, long denominator) {
        return divide(BigDecimal.valueOf(numerator), BigDecimal.valueOf(denominator));
    }

    public static BigDecimal multiply(BigDecimal left, BigDecimal right) {
        return left.multiply(right, MATH_CONTEXT);
    }

    public static BigDecimal add(BigDecimal left, BigDecimal right) {
        return left.add(right, MATH_CONTEXT);
    }

    public static BigDecimal subtract(BigDecimal left, BigDecimal right) {
        return left.subtract(right, MATH_CONTEXT);
    }
}
