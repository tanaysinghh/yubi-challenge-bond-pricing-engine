package com.yubi.bondengine.daycount;

import com.yubi.bondengine.time.CouponCycle;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class Thirty360EuropeanTest {

    private final DayCountConvention thirty360E = DayCountConventions.THIRTY_360_EUROPEAN;

    @ParameterizedTest(name = "{0} to {1} -> {2} days")
    @CsvSource({
            "2007-01-15, 2007-07-15, 180",
            "2007-01-31, 2007-03-31, 60",
            "2007-01-29, 2007-03-31, 61",
            "2007-02-28, 2007-08-31, 182",
            "2008-02-29, 2009-02-28, 359",
            "2007-03-31, 2007-04-30, 30",
            "2006-08-31, 2007-02-28, 178",
            "2024-05-31, 2024-05-31, 0"
    })
    void capsBothDaysAtThirty(LocalDate start, LocalDate end, long expectedDays) {
        assertThat(thirty360E.dayCount(start, end)).isEqualTo(expectedDays);
    }

    @Test
    void ignoresEndOfMonthFlag() {
        CouponCycle endOfMonthCycle = new CouponCycle(LocalDate.of(2030, 8, 31), Frequency.SEMI_ANNUAL, true);

        long days = thirty360E.dayCount(
                AccrualPeriod.of(LocalDate.of(2007, 2, 28), LocalDate.of(2007, 8, 31), endOfMonthCycle));

        assertThat(days).isEqualTo(182);
    }

    @Test
    void regularSemiAnnualPeriodIsExactlyHalfAYear() {
        assertThat(thirty360E.yearFraction(LocalDate.of(2025, 3, 15), LocalDate.of(2025, 9, 15)))
                .isEqualByComparingTo("0.5");
    }
}
