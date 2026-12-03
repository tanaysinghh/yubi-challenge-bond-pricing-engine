package com.yubi.bondengine.daycount;

import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ActualActualIcmaTest {

    private static final BigDecimal TOLERANCE = new BigDecimal("1e-12");

    private final DayCountConvention icma = DayCountConventions.ACT_ACT_ICMA;

    @ParameterizedTest(name = "{0}: {1} to {2}, reference ending {3}, {4} per year -> {5}")
    @CsvSource({
            "regular semi-annual period,          2003-11-01, 2004-05-01, 2004-05-01, 2, 0.500000000000",
            "short first period annual,           1999-02-01, 1999-07-01, 1999-07-01, 1, 0.410958904110",
            "regular period after short first,    1999-07-01, 2000-07-01, 2000-07-01, 1, 1.000000000000",
            "long first period semi-annual,       2002-08-15, 2003-07-15, 2003-07-15, 2, 0.915760869565",
            "regular period after long first,     2003-07-15, 2004-01-15, 2004-01-15, 2, 0.500000000000",
            "penultimate regular period,          1999-07-30, 2000-01-30, 2000-01-30, 2, 0.500000000000",
            "short final period semi-annual,      2000-01-30, 2000-06-30, 2000-07-30, 2, 0.417582417582"
    })
    void matchesIsdaReferenceExamples(String description, LocalDate start, LocalDate end,
                                      LocalDate referenceEnd, int paymentsPerYear, BigDecimal expected) {
        CouponCycle cycle = new CouponCycle(referenceEnd, Frequency.ofPaymentsPerYear(paymentsPerYear), false);

        BigDecimal fraction = icma.yearFraction(AccrualPeriod.of(start, end, cycle));

        assertThat(fraction).isCloseTo(expected, within(TOLERANCE));
    }

    @Test
    void longFirstPeriodIsTheSumOfItsNotionalPeriods() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2003, 7, 15), Frequency.SEMI_ANNUAL, false);

        BigDecimal fraction = icma.yearFraction(
                AccrualPeriod.of(LocalDate.of(2002, 8, 15), LocalDate.of(2003, 7, 15), cycle));

        BigDecimal firstNotional = new BigDecimal(153).divide(new BigDecimal(2 * 184), Precision.MATH_CONTEXT);
        BigDecimal secondNotional = new BigDecimal("0.5");
        assertThat(fraction).isCloseTo(firstNotional.add(secondNotional), within(new BigDecimal("1e-30")));
    }

    @Test
    void regularQuarterlyPeriodIsExactlyOneQuarter() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 3, 15), Frequency.QUARTERLY, false);

        BigDecimal fraction = icma.yearFraction(
                AccrualPeriod.of(LocalDate.of(2024, 12, 15), LocalDate.of(2025, 3, 15), cycle));

        assertThat(fraction).isEqualByComparingTo("0.25");
    }

    @Test
    void accrualInsideARegularPeriodUsesTheFullReferencePeriodLength() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2034, 6, 30), Frequency.SEMI_ANNUAL, true);

        BigDecimal fraction = icma.yearFraction(
                AccrualPeriod.of(LocalDate.of(2024, 12, 31), LocalDate.of(2025, 3, 15), cycle));

        assertThat(fraction).isCloseTo(new BigDecimal(74).divide(new BigDecimal(2 * 181),
                Precision.MATH_CONTEXT), within(new BigDecimal("1e-30")));
    }

    @Test
    void leapYearRegularAnnualPeriodIsExactlyOne() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 3, 1), Frequency.ANNUAL, false);

        BigDecimal fraction = icma.yearFraction(
                AccrualPeriod.of(LocalDate.of(2023, 3, 1), LocalDate.of(2024, 3, 1), cycle));

        assertThat(fraction).isEqualByComparingTo("1");
    }

    @Test
    void zeroLengthPeriodIsZero() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2025, 6, 30), Frequency.SEMI_ANNUAL, false);
        LocalDate date = LocalDate.of(2025, 1, 15);

        assertThat(icma.yearFraction(AccrualPeriod.of(date, date, cycle))).isEqualByComparingTo("0");
    }

    @Test
    void rejectsPeriodWithoutCouponCycle() {
        assertThatThrownBy(() -> icma.yearFraction(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 7, 1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("coupon cycle");
    }

    @Test
    void dayCountIsActualDays() {
        assertThat(icma.dayCount(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1))).isEqualTo(29);
    }
}
