package com.yubi.bondengine.numeric;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class BigMath {

    private static final MathContext INTERNAL = Precision.INTERNAL_MATH_CONTEXT;
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal REDUCTION_UPPER_BOUND = new BigDecimal("1.5");
    private static final BigDecimal SERIES_EPSILON = BigDecimal.ONE.movePointLeft(INTERNAL.getPrecision() + 5);
    private static final int MAX_BINARY_EXPONENT = 100_000_000;

    private static final BigDecimal LN_2 = lnBySeries(TWO);
    private static final BigDecimal LN_10 = lnBySeries(new BigDecimal("1.25"))
            .add(LN_2.multiply(BigDecimal.valueOf(3), INTERNAL), INTERNAL);

    private BigMath() {
    }

    public static BigDecimal ln(BigDecimal x) {
        return lnExtended(x).round(Precision.MATH_CONTEXT);
    }

    public static BigDecimal exp(BigDecimal x) {
        return expExtended(x).round(Precision.MATH_CONTEXT);
    }

    public static BigDecimal pow(BigDecimal base, BigDecimal exponent) {
        if (exponent.signum() == 0) {
            return BigDecimal.ONE;
        }
        if (isSmallInteger(exponent)) {
            return base.pow(exponent.intValueExact(), INTERNAL).round(Precision.MATH_CONTEXT);
        }
        if (base.signum() <= 0) {
            throw new ArithmeticException("Non-integer power of non-positive base: " + base + "^" + exponent);
        }
        return expExtended(exponent.multiply(lnExtended(base), INTERNAL)).round(Precision.MATH_CONTEXT);
    }

    private static BigDecimal lnExtended(BigDecimal x) {
        if (x.signum() <= 0) {
            throw new ArithmeticException("Logarithm is undefined for " + x);
        }
        int decimalExponent = x.precision() - x.scale() - 1;
        BigDecimal mantissa = x.movePointLeft(decimalExponent);
        int halvings = 0;
        while (mantissa.compareTo(REDUCTION_UPPER_BOUND) >= 0) {
            mantissa = mantissa.divide(TWO, INTERNAL);
            halvings++;
        }
        return lnBySeries(mantissa)
                .add(LN_2.multiply(BigDecimal.valueOf(halvings), INTERNAL), INTERNAL)
                .add(LN_10.multiply(BigDecimal.valueOf(decimalExponent), INTERNAL), INTERNAL);
    }

    private static BigDecimal lnBySeries(BigDecimal m) {
        BigDecimal z = m.subtract(BigDecimal.ONE).divide(m.add(BigDecimal.ONE), INTERNAL);
        BigDecimal zSquared = z.multiply(z, INTERNAL);
        BigDecimal power = z;
        BigDecimal sum = z;
        for (long denominator = 3; ; denominator += 2) {
            power = power.multiply(zSquared, INTERNAL);
            BigDecimal term = power.divide(BigDecimal.valueOf(denominator), INTERNAL);
            if (term.abs().compareTo(SERIES_EPSILON) < 0) {
                break;
            }
            sum = sum.add(term, INTERNAL);
        }
        return sum.multiply(TWO, INTERNAL);
    }

    private static BigDecimal expExtended(BigDecimal x) {
        if (x.signum() == 0) {
            return BigDecimal.ONE;
        }
        BigDecimal multiplesOfLn2 = x.divide(LN_2, INTERNAL).setScale(0, RoundingMode.HALF_EVEN);
        if (multiplesOfLn2.abs().compareTo(BigDecimal.valueOf(MAX_BINARY_EXPONENT)) > 0) {
            throw new ArithmeticException("Exponent out of range: " + x);
        }
        int binaryExponent = multiplesOfLn2.intValueExact();
        BigDecimal remainder = x.subtract(LN_2.multiply(multiplesOfLn2, INTERNAL), INTERNAL);

        BigDecimal term = BigDecimal.ONE;
        BigDecimal sum = BigDecimal.ONE;
        for (long n = 1; ; n++) {
            term = term.multiply(remainder, INTERNAL).divide(BigDecimal.valueOf(n), INTERNAL);
            if (term.abs().compareTo(SERIES_EPSILON) < 0) {
                break;
            }
            sum = sum.add(term, INTERNAL);
        }
        BigDecimal scale = TWO.pow(Math.abs(binaryExponent), INTERNAL);
        return binaryExponent >= 0 ? sum.multiply(scale, INTERNAL) : sum.divide(scale, INTERNAL);
    }

    private static boolean isSmallInteger(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() <= 0 && stripped.abs().compareTo(BigDecimal.valueOf(999_999_999)) <= 0;
    }
}
