package com.yubi.bondengine.numeric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BigMathTest {

    @ParameterizedTest(name = "ln({0}) = {1} (Python decimal, 34 digits)")
    @CsvSource({
            "2,     0.6931471805599453094172321214581766",
            "10,    2.302585092994045684017991454684364",
            "1e-30, -69.07755278982137052053974364053093",
            "1,     0"
    })
    void naturalLogarithmMatchesReferenceToAllDigits(BigDecimal x, BigDecimal expected) {
        assertThat(BigMath.ln(x)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "exp({0}) = {1} (Python decimal, 34 digits)")
    @CsvSource({
            "1,   2.718281828459045235360287471352662",
            "-50, 1.928749847963917783017342816527013E-22",
            "0,   1"
    })
    void exponentialMatchesReferenceToAllDigits(BigDecimal x, BigDecimal expected) {
        assertThat(BigMath.exp(x)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0}^{1} = {2} (Python decimal, 34 digits)")
    @CsvSource({
            "2,    0.5,  1.414213562373095048801688724209698",
            "1.03, -2.5, 0.9287673467473778417343508597239635",
            "1.05, 10,   1.62889462677744140625",
            "7,    0,    1"
    })
    void powerMatchesReferenceToAllDigits(BigDecimal base, BigDecimal exponent, BigDecimal expected) {
        assertThat(BigMath.pow(base, exponent)).isEqualByComparingTo(expected);
    }

    @Test
    void integerPowersMatchBigDecimalPow() {
        BigDecimal base = new BigDecimal("1.0325");

        assertThat(BigMath.pow(base, new BigDecimal("40"))).isEqualByComparingTo(base.pow(40, Precision.MATH_CONTEXT));
        assertThat(BigMath.pow(base, new BigDecimal("-3.000")))
                .isEqualByComparingTo(BigDecimal.ONE.divide(base.pow(3), Precision.MATH_CONTEXT));
    }

    @Test
    void negativeIntegerPowerOfNegativeBaseIsAllowed() {
        assertThat(BigMath.pow(new BigDecimal("-2"), new BigDecimal("-2"))).isEqualByComparingTo("0.25");
    }

    @Test
    void rejectsUndefinedInputs() {
        assertThatThrownBy(() -> BigMath.ln(BigDecimal.ZERO)).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> BigMath.ln(new BigDecimal("-1"))).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> BigMath.pow(new BigDecimal("-2"), new BigDecimal("0.5")))
                .isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> BigMath.exp(new BigDecimal("1e12"))).isInstanceOf(ArithmeticException.class);
    }
}
