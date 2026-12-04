package com.yubi.bondengine.domain;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BondTest {

    private static Bond.Builder valid() {
        return Bond.builder()
                .faceValue("1000")
                .couponRate("0.0725")
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2034, 1, 15));
    }

    @Test
    void builderAppliesDocumentedDefaults() {
        Bond bond = valid().build();

        assertThat(bond.frequency()).isEqualTo(Frequency.SEMI_ANNUAL);
        assertThat(bond.dayCount()).isSameAs(DayCountConventions.ACT_ACT_ICMA);
        assertThat(bond.couponBusinessDayConvention()).isEqualTo(BusinessDayConvention.FOLLOWING);
        assertThat(bond.maturityBusinessDayConvention()).isEqualTo(BusinessDayConvention.FOLLOWING);
        assertThat(bond.exCouponDays()).isZero();
        assertThat(bond.exCouponDayType()).isEqualTo(ExCouponDayType.BUSINESS_DAYS);
        assertThat(bond.accrueToAdjustedMaturity()).isFalse();
        assertThat(bond.calendar()).isSameAs(HolidayCalendars.WEEKENDS);
        assertThat(bond.endOfMonth()).isFalse();
        assertThat(bond.settlementLagDays()).isEqualTo(1);
        assertThat(bond.stubConvention()).isEqualTo(StubConvention.SHORT_FIRST);
    }

    @Test
    void couponCycleIsAnchoredOnMaturityForBackwardGeneration() {
        Bond bond = valid().build();

        assertThat(bond.couponCycle().anchor()).isEqualTo(bond.maturityDate());
    }

    @Test
    void couponCycleIsAnchoredOnIssueForForwardGeneration() {
        Bond bond = valid().stubConvention(StubConvention.SHORT_LAST).build();

        assertThat(bond.couponCycle().anchor()).isEqualTo(bond.issueDate());
    }

    @Test
    void zeroCouponRateIsAllowed() {
        assertThat(valid().couponRate("0").build().couponRate()).isZero();
    }

    @Test
    void rejectsMaturityOnIssueDate() {
        assertThatThrownBy(() -> valid().maturityDate(LocalDate.of(2024, 1, 15)).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be after issue");
    }

    @Test
    void rejectsMaturityBeforeIssue() {
        assertThatThrownBy(() -> valid().maturityDate(LocalDate.of(2023, 1, 15)).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonPositiveFaceValue() {
        assertThatThrownBy(() -> valid().faceValue("0").build()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> valid().faceValue("-100").build()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNegativeCouponRate() {
        assertThatThrownBy(() -> valid().couponRate("-0.01").build()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNegativeSettlementLag() {
        assertThatThrownBy(() -> valid().settlementLagDays(-1).build()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMissingFields() {
        assertThatThrownBy(() -> valid().issueDate(null).build()).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> valid().dayCount(null).build()).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> valid().calendar(null).build()).isInstanceOf(NullPointerException.class);
    }

    @Test
    void cashFlowRejectsZeroLengthAccrual() {
        LocalDate date = LocalDate.of(2025, 1, 15);

        assertThatThrownBy(() -> new CashFlow(1, date, date, date, java.math.BigDecimal.ZERO,
                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
