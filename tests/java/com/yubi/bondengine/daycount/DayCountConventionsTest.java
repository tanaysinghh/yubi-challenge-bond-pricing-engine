package com.yubi.bondengine.daycount;

import com.yubi.bondengine.time.CouponCycle;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DayCountConventionsTest {

    private static final CouponCycle SEMI_ANNUAL_CYCLE =
            new CouponCycle(LocalDate.of(2030, 6, 15), Frequency.SEMI_ANNUAL, false);

    static List<DayCountConvention> conventions() {
        return DayCountConventions.all();
    }

    @ParameterizedTest(name = "{0} resolves")
    @CsvSource({
            "30U/360, 30U/360", "30/360 US, 30U/360", "30/360, 30U/360", "bond basis, 30U/360",
            "30E/360, 30E/360", "30/360 European, 30E/360", "Eurobond Basis, 30E/360",
            "ACT/360, ACT/360", "actual/360, ACT/360",
            "ACT/365F, ACT/365F", "ACT/365 Fixed, ACT/365F", "act/365_fixed, ACT/365F",
            "ACT/ACT ICMA, ACT/ACT ICMA", "act/act isma, ACT/ACT ICMA", "Actual/Actual ICMA, ACT/ACT ICMA",
            "ACT/ACT SEBI, ACT/ACT SEBI", "act/act india, ACT/ACT SEBI"
    })
    void resolvesNamesAndAliases(String alias, String canonicalName) {
        assertThat(DayCountConventions.byName(alias).name()).isEqualTo(canonicalName);
    }

    @Test
    void rejectsUnknownName() {
        assertThatThrownBy(() -> DayCountConventions.byName("ACT/ACT AFB"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown day-count convention");
    }

    @Test
    void rejectsNullName() {
        assertThatThrownBy(() -> DayCountConventions.byName(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "{0}: zero-length period is zero")
    @MethodSource("conventions")
    void zeroLengthPeriodIsZero(DayCountConvention convention) {
        LocalDate date = LocalDate.of(2024, 2, 29);

        AccrualPeriod period = AccrualPeriod.of(date, date, SEMI_ANNUAL_CYCLE);

        assertThat(convention.dayCount(period)).isZero();
        assertThat(convention.yearFraction(period)).isEqualByComparingTo("0");
    }

    @ParameterizedTest(name = "{0}: reversed dates are rejected")
    @MethodSource("conventions")
    void rejectsEndBeforeStart(DayCountConvention convention) {
        assertThatThrownBy(() -> convention.yearFraction(
                AccrualPeriod.of(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 1), SEMI_ANNUAL_CYCLE)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "{0}: leap day period is positive")
    @MethodSource("conventions")
    void accrualAcrossLeapDayIsPositive(DayCountConvention convention) {
        AccrualPeriod period = AccrualPeriod.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1), SEMI_ANNUAL_CYCLE);

        assertThat(convention.yearFraction(period)).isPositive();
    }

    @Test
    void leapDayIsCountedByActualConventionsOnly() {
        LocalDate start = LocalDate.of(2024, 2, 28);
        LocalDate end = LocalDate.of(2024, 3, 1);

        assertThat(DayCountConventions.ACT_365_FIXED.dayCount(start, end)).isEqualTo(2);
        assertThat(DayCountConventions.ACT_360.dayCount(start, end)).isEqualTo(2);
        assertThat(DayCountConventions.THIRTY_360_US.dayCount(start, end)).isEqualTo(3);
        assertThat(DayCountConventions.THIRTY_360_EUROPEAN.dayCount(start, end)).isEqualTo(3);
    }

    @Test
    void thirtyFirstOfMonthHandlingDiffersBetweenUsAndEuropean() {
        LocalDate start = LocalDate.of(2025, 5, 29);
        LocalDate end = LocalDate.of(2025, 8, 31);

        assertThat(DayCountConventions.THIRTY_360_US.dayCount(start, end)).isEqualTo(92);
        assertThat(DayCountConventions.THIRTY_360_EUROPEAN.dayCount(start, end)).isEqualTo(91);
    }

    @Test
    void namesAreUnique() {
        assertThat(DayCountConventions.all()).extracting(DayCountConvention::name).doesNotHaveDuplicates();
    }
}
