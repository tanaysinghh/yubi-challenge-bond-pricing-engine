package com.yubi.bondengine.daycount;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ActualFixedDenominatorTest {

    private static final BigDecimal TOLERANCE = new BigDecimal("1e-30");

    @ParameterizedTest(name = "ACT/360 {0} to {1} = {2} days -> {3}")
    @CsvSource({
            "2007-01-01, 2007-07-01, 181, 0.5027777777777777777777777777777778",
            "2008-01-01, 2009-01-01, 366, 1.016666666666666666666666666666667",
            "2007-01-01, 2008-01-01, 365, 1.013888888888888888888888888888889",
            "2024-02-28, 2024-03-01, 2,   0.005555555555555555555555555555555556",
            "2023-02-28, 2023-03-01, 1,   0.002777777777777777777777777777777778",
            "2024-03-15, 2024-03-15, 0,   0"
    })
    void actual360(LocalDate start, LocalDate end, long days, BigDecimal expected) {
        assertThat(DayCountConventions.ACT_360.dayCount(start, end)).isEqualTo(days);
        assertThat(DayCountConventions.ACT_360.yearFraction(start, end)).isCloseTo(expected, within(TOLERANCE));
    }

    @ParameterizedTest(name = "ACT/365F {0} to {1} = {2} days -> {3}")
    @CsvSource({
            "2007-01-01, 2007-07-01, 181, 0.4958904109589041095890410958904110",
            "2008-01-01, 2009-01-01, 366, 1.002739726027397260273972602739726",
            "2007-01-01, 2008-01-01, 365, 1",
            "2024-02-28, 2024-03-01, 2,   0.005479452054794520547945205479452055",
            "2020-02-29, 2021-02-28, 365, 1",
            "2024-03-15, 2024-03-15, 0,   0"
    })
    void actual365Fixed(LocalDate start, LocalDate end, long days, BigDecimal expected) {
        assertThat(DayCountConventions.ACT_365_FIXED.dayCount(start, end)).isEqualTo(days);
        assertThat(DayCountConventions.ACT_365_FIXED.yearFraction(start, end)).isCloseTo(expected, within(TOLERANCE));
    }
}
