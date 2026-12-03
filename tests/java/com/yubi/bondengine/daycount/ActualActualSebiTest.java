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
import static org.assertj.core.api.Assertions.within;

class ActualActualSebiTest {

    private static final BigDecimal TOLERANCE = new BigDecimal("1e-30");
    private static final LocalDate SEBI_EXAMPLE_MATURITY = LocalDate.of(2018, 11, 13);

    private final DayCountConvention sebi = DayCountConventions.ACT_ACT_SEBI;

    private BigDecimal fraction(LocalDate start, LocalDate end, LocalDate anchor, Frequency frequency, boolean eom) {
        return sebi.yearFraction(AccrualPeriod.of(start, end, new CouponCycle(anchor, frequency, eom)));
    }

    @ParameterizedTest(name = "SEBI circular example annual period {0} to {1} is one full year")
    @CsvSource({
            "2013-11-13, 2014-11-13",
            "2014-11-13, 2015-11-13",
            "2015-11-13, 2016-11-13",
            "2016-11-13, 2017-11-13",
            "2017-11-13, 2018-11-13"
    })
    void sebiCircularExampleAnnualPeriodsAreExactlyOneYear(LocalDate start, LocalDate end) {
        BigDecimal fraction = fraction(start, end, SEBI_EXAMPLE_MATURITY, Frequency.ANNUAL, false);

        assertThat(fraction).isEqualByComparingTo("1");
        assertThat(new BigDecimal("1000000").multiply(new BigDecimal("0.0895")).multiply(fraction))
                .isEqualByComparingTo("89500");
    }

    @ParameterizedTest(name = "semi-annual {0} to {1} = {2} days over {3}")
    @CsvSource({
            "2015-11-13, 2016-05-13, 182, 366",
            "2016-05-13, 2016-11-13, 184, 366",
            "2016-11-13, 2017-05-13, 181, 365",
            "2017-05-13, 2017-11-13, 184, 365"
    })
    void leapYearBasisAppliesToTheWholeOneYearPeriodRegardlessOfFrequency(
            LocalDate start, LocalDate end, long days, long basis) {
        BigDecimal fraction = fraction(start, end, SEBI_EXAMPLE_MATURITY, Frequency.SEMI_ANNUAL, false);

        assertThat(fraction).isCloseTo(Precision.ratio(days, basis), within(TOLERANCE));
    }

    @Test
    void brokenPeriodInsideLeapYearUses366() {
        BigDecimal fraction = fraction(LocalDate.of(2015, 11, 13), LocalDate.of(2016, 3, 1),
                SEBI_EXAMPLE_MATURITY, Frequency.ANNUAL, false);

        assertThat(fraction).isCloseTo(Precision.ratio(109, 366), within(TOLERANCE));
    }

    @Test
    void longStubCrossingYearBoundaryUsesEachYearsBasis() {
        BigDecimal fraction = fraction(LocalDate.of(2015, 6, 1), LocalDate.of(2016, 11, 13),
                SEBI_EXAMPLE_MATURITY, Frequency.ANNUAL, false);

        assertThat(fraction).isCloseTo(Precision.ratio(165, 365).add(BigDecimal.ONE), within(TOLERANCE));
    }

    @Test
    void yearStartingOnLeapDayIsACommonYear() {
        BigDecimal fraction = fraction(LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 28),
                LocalDate.of(2025, 2, 28), Frequency.ANNUAL, true);

        assertThat(fraction).isEqualByComparingTo("1");
    }

    @Test
    void yearEndingOnLeapDayIsALeapYear() {
        BigDecimal fraction = fraction(LocalDate.of(2027, 2, 28), LocalDate.of(2028, 2, 29),
                LocalDate.of(2028, 2, 29), Frequency.ANNUAL, true);

        assertThat(fraction).isEqualByComparingTo("1");
    }

    @Test
    void withoutCycleTheYearEndsOnTheAccrualEndDate() {
        assertThat(sebi.yearFraction(LocalDate.of(2023, 6, 1), LocalDate.of(2024, 6, 1)))
                .isEqualByComparingTo("1");
        assertThat(sebi.yearFraction(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 3, 1)))
                .isCloseTo(Precision.ratio(60, 366), within(TOLERANCE));
        assertThat(sebi.yearFraction(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 1)))
                .isCloseTo(Precision.ratio(59, 365), within(TOLERANCE));
    }

    @Test
    void leapDayDetectionUsesExclusiveStartAndInclusiveEnd() {
        assertThat(ActualActualSebi.containsLeapDay(LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 28))).isFalse();
        assertThat(ActualActualSebi.containsLeapDay(LocalDate.of(2023, 2, 28), LocalDate.of(2024, 2, 29))).isTrue();
        assertThat(ActualActualSebi.containsLeapDay(LocalDate.of(2023, 3, 1), LocalDate.of(2024, 3, 1))).isTrue();
        assertThat(ActualActualSebi.containsLeapDay(LocalDate.of(2024, 3, 1), LocalDate.of(2025, 3, 1))).isFalse();
    }

    @Test
    void dayCountIsActualDays() {
        assertThat(sebi.dayCount(LocalDate.of(2016, 2, 1), LocalDate.of(2016, 3, 1))).isEqualTo(29);
    }
}
