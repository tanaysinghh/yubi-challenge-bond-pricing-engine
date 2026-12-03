package com.yubi.bondengine.time;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CouponCycleTest {

    @Test
    void rollsFromTheAnchorWithoutDayOfMonthDrift() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 3, 31), Frequency.SEMI_ANNUAL, false);

        assertThat(cycle.dateAt(-1)).isEqualTo(LocalDate.of(2029, 9, 30));
        assertThat(cycle.dateAt(-2)).isEqualTo(LocalDate.of(2029, 3, 31));
        assertThat(cycle.dateAt(-3)).isEqualTo(LocalDate.of(2028, 9, 30));
    }

    @Test
    void endOfMonthRuleKeepsMonthEnds() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 2, 28), Frequency.SEMI_ANNUAL, true);

        assertThat(cycle.endOfMonthApplies()).isTrue();
        assertThat(cycle.dateAt(-1)).isEqualTo(LocalDate.of(2029, 8, 31));
        assertThat(cycle.dateAt(-4)).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @Test
    void withoutEndOfMonthRuleFebruaryAnchorKeepsItsDay() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 2, 28), Frequency.SEMI_ANNUAL, false);

        assertThat(cycle.dateAt(-1)).isEqualTo(LocalDate.of(2029, 8, 28));
        assertThat(cycle.dateAt(-4)).isEqualTo(LocalDate.of(2028, 2, 28));
    }

    @Test
    void endOfMonthFlagHasNoEffectWhenAnchorIsNotMonthEnd() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 4, 29), Frequency.QUARTERLY, true);

        assertThat(cycle.endOfMonthApplies()).isFalse();
        assertThat(cycle.dateAt(-1)).isEqualTo(LocalDate.of(2030, 1, 29));
    }

    @ParameterizedTest(name = "{0} lies in the period starting at offset {1}")
    @CsvSource({
            "2030-06-15, 0",
            "2030-06-14, -1",
            "2030-12-14, 0",
            "2030-12-15, 1",
            "2025-01-01, -11",
            "2040-06-15, 20"
    })
    void findsThePeriodContainingADate(LocalDate date, int expectedIndex) {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 6, 15), Frequency.SEMI_ANNUAL, false);

        int index = cycle.periodIndexOnOrBefore(date);

        assertThat(index).isEqualTo(expectedIndex);
        assertThat(cycle.dateAt(index)).isBeforeOrEqualTo(date);
        assertThat(cycle.dateAt(index + 1)).isAfter(date);
    }

    @Test
    void identifiesRegularPeriods() {
        CouponCycle cycle = new CouponCycle(LocalDate.of(2030, 6, 15), Frequency.SEMI_ANNUAL, false);

        assertThat(cycle.isRegularPeriod(LocalDate.of(2029, 12, 15), LocalDate.of(2030, 6, 15))).isTrue();
        assertThat(cycle.isRegularPeriod(LocalDate.of(2029, 12, 16), LocalDate.of(2030, 6, 15))).isFalse();
        assertThat(cycle.isRegularPeriod(LocalDate.of(2029, 6, 15), LocalDate.of(2030, 6, 15))).isFalse();
    }

    @Test
    void frequencyResolvesFromPaymentsPerYear() {
        assertThat(Frequency.ofPaymentsPerYear(4)).isEqualTo(Frequency.QUARTERLY);
        assertThat(Frequency.MONTHLY.monthsPerPeriod()).isEqualTo(1);
        assertThatThrownBy(() -> Frequency.ofPaymentsPerYear(3)).isInstanceOf(IllegalArgumentException.class);
    }
}
