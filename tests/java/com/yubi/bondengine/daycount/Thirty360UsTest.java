package com.yubi.bondengine.daycount;

import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class Thirty360UsTest {

    private final DayCountConvention thirty360Us = DayCountConventions.THIRTY_360_US;

    @ParameterizedTest(name = "{0} to {1} -> {2} days")
    @CsvSource({
            "2007-01-15, 2007-07-15, 180",
            "2007-01-31, 2007-03-31, 60",
            "2007-01-30, 2007-03-31, 60",
            "2007-01-29, 2007-03-31, 62",
            "2007-03-31, 2007-04-30, 30",
            "2007-02-28, 2007-08-31, 183",
            "2008-02-29, 2009-02-28, 359",
            "2007-12-31, 2008-12-31, 360",
            "2024-01-01, 2024-01-01, 0"
    })
    void countsDaysWithoutEndOfMonthRule(LocalDate start, LocalDate end, long expectedDays) {
        assertThat(thirty360Us.dayCount(start, end)).isEqualTo(expectedDays);
        assertThat(thirty360Us.yearFraction(start, end))
                .isEqualByComparingTo(BigDecimal.valueOf(expectedDays)
                        .divide(BigDecimal.valueOf(360), Precision.MATH_CONTEXT));
    }

    @ParameterizedTest(name = "EOM bond {0} to {1} -> {2} days")
    @CsvSource({
            "2007-02-28, 2007-08-31, 180",
            "2008-02-29, 2008-08-31, 180",
            "2008-02-29, 2009-02-28, 360",
            "2007-08-31, 2008-02-29, 179",
            "2007-02-28, 2007-02-28, 0"
    })
    void appliesFebruaryRulesWhenEndOfMonthRuleApplies(LocalDate start, LocalDate end, long expectedDays) {
        CouponCycle endOfMonthCycle = new CouponCycle(LocalDate.of(2030, 8, 31), Frequency.SEMI_ANNUAL, true);

        assertThat(thirty360Us.dayCount(AccrualPeriod.of(start, end, endOfMonthCycle))).isEqualTo(expectedDays);
    }

    @ParameterizedTest(name = "EOM flag set but anchor {0} is not month end")
    @CsvSource({"2030-08-30", "2030-02-27"})
    void ignoresFebruaryRulesWhenCycleAnchorIsNotMonthEnd(LocalDate anchor) {
        CouponCycle cycle = new CouponCycle(anchor, Frequency.SEMI_ANNUAL, true);

        long days = thirty360Us.dayCount(
                AccrualPeriod.of(LocalDate.of(2007, 2, 28), LocalDate.of(2007, 8, 31), cycle));

        assertThat(days).isEqualTo(183);
    }
}
