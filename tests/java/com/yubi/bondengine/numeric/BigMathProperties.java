package com.yubi.bondengine.numeric;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class BigMathProperties {

    private static final BigDecimal RELATIVE_TOLERANCE = new BigDecimal("1e-31");

    @Provide
    Arbitrary<BigDecimal> positives() {
        return Arbitraries.oneOf(
                Arbitraries.bigDecimals().between(new BigDecimal("0.000001"), new BigDecimal("10")).ofScale(12),
                Arbitraries.bigDecimals().between(new BigDecimal("10"), new BigDecimal("1e12")).ofScale(4));
    }

    @Provide
    Arbitrary<BigDecimal> exponents() {
        return Arbitraries.bigDecimals().between(new BigDecimal("-60"), new BigDecimal("60")).ofScale(10);
    }

    @Property(tries = 300)
    void expInvertsLn(@ForAll("positives") BigDecimal x) {
        assertRelativelyClose(BigMath.exp(BigMath.ln(x)), x);
    }

    @Property(tries = 300)
    void lnOfProductIsSumOfLns(@ForAll("positives") BigDecimal x, @ForAll("positives") BigDecimal y) {
        BigDecimal left = BigMath.ln(x.multiply(y));
        BigDecimal right = BigMath.ln(x).add(BigMath.ln(y));
        assertThat(left.subtract(right).abs()).isLessThan(new BigDecimal("1e-30"));
    }

    @Property(tries = 300)
    void powerOfSumIsProductOfPowers(@ForAll("bases") BigDecimal base,
                                     @ForAll("exponents") BigDecimal a,
                                     @ForAll("exponents") BigDecimal b) {
        assertRelativelyClose(BigMath.pow(base, a.add(b)), BigMath.pow(base, a).multiply(BigMath.pow(base, b)));
    }

    @Provide
    Arbitrary<BigDecimal> bases() {
        return Arbitraries.bigDecimals().between(new BigDecimal("0.02"), new BigDecimal("11")).ofScale(8);
    }

    private static void assertRelativelyClose(BigDecimal actual, BigDecimal expected) {
        BigDecimal relativeError = actual.subtract(expected).abs()
                .divide(expected.abs(), Precision.MATH_CONTEXT);
        assertThat(relativeError).isLessThan(RELATIVE_TOLERANCE);
    }
}
