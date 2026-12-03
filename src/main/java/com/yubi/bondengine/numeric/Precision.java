package com.yubi.bondengine.numeric;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class Precision {

    public static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_EVEN;
    public static final int SIGNIFICANT_DIGITS = 34;
    public static final MathContext MATH_CONTEXT = new MathContext(SIGNIFICANT_DIGITS, ROUNDING_MODE);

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
}
