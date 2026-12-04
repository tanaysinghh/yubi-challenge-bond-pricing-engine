package com.yubi.bondengine.domain;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class IndianCorporateBondTest {

    private static final BigDecimal TEN_LAKH = new BigDecimal("1000000");

    private final CashFlowScheduleGenerator generator = new CashFlowScheduleGenerator();

    @Test
    void presetAppliesSebiConventions() {
        Bond bond = IndianCorporateBond.of(TEN_LAKH, new BigDecimal("0.0895"),
                LocalDate.of(2013, 11, 13), LocalDate.of(2018, 11, 13));

        assertThat(bond.frequency()).isEqualTo(Frequency.ANNUAL);
        assertThat(bond.dayCount()).isSameAs(DayCountConventions.ACT_ACT_SEBI);
        assertThat(bond.calendar()).isSameAs(HolidayCalendars.nse());
        assertThat(bond.couponBusinessDayConvention()).isEqualTo(BusinessDayConvention.FOLLOWING);
        assertThat(bond.maturityBusinessDayConvention()).isEqualTo(BusinessDayConvention.PRECEDING);
        assertThat(bond.accrueToAdjustedMaturity()).isTrue();
        assertThat(bond.settlementLagDays()).isEqualTo(1);
        assertThat(bond.exCouponDays()).isEqualTo(15);
        assertThat(bond.exCouponDayType()).isEqualTo(ExCouponDayType.CALENDAR_DAYS);
    }

    @Test
    void sebiCircularExamplePaysEqualCouponsIncludingTheLeapYear() {
        Bond bond = IndianCorporateBond.of(TEN_LAKH, new BigDecimal("0.0895"),
                LocalDate.of(2013, 11, 13), LocalDate.of(2018, 11, 13));

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).hasSize(5);
        assertThat(flows).allSatisfy(flow -> assertThat(flow.couponAmount()).isEqualByComparingTo("89500"));
        assertThat(flows.getLast().totalAmount()).isEqualByComparingTo("1089500");
    }

    @Test
    void sebiCircularExampleSundayCouponIsPaidNextDayWithoutExtraInterestOrScheduleShift() {
        Bond bond = IndianCorporateBond.of(TEN_LAKH, new BigDecimal("0.0895"),
                LocalDate.of(2013, 11, 13), LocalDate.of(2018, 11, 13));

        List<CashFlow> flows = generator.generate(bond);

        CashFlow sundayCoupon = flows.get(2);
        assertThat(sundayCoupon.accrualEndDate()).isEqualTo(LocalDate.of(2016, 11, 13));
        assertThat(sundayCoupon.paymentDate()).isEqualTo(LocalDate.of(2016, 11, 14));
        assertThat(sundayCoupon.couponAmount()).isEqualByComparingTo("89500");
        assertThat(flows.get(3).accrualStartDate()).isEqualTo(LocalDate.of(2016, 11, 13));
    }

    @Test
    void redemptionOnHolidayIsPaidOnPreviousWorkingDayWithInterestToThatDate() {
        Bond bond = IndianCorporateBond.of(TEN_LAKH, new BigDecimal("0.0895"),
                LocalDate.of(2023, 3, 31), LocalDate.of(2026, 3, 31));

        List<CashFlow> flows = generator.generate(bond);

        CashFlow last = flows.getLast();
        assertThat(bond.redemptionDate()).isEqualTo(LocalDate.of(2026, 3, 30));
        assertThat(last.accrualEndDate()).isEqualTo(LocalDate.of(2026, 3, 30));
        assertThat(last.paymentDate()).isEqualTo(LocalDate.of(2026, 3, 30));
        assertThat(last.yearFraction()).isCloseTo(Precision.ratio(364, 365), within(new BigDecimal("1e-30")));
        assertThat(last.couponAmount()).isCloseTo(
                new BigDecimal("89500").multiply(Precision.ratio(364, 365)), within(new BigDecimal("1e-25")));
        assertThat(flows.get(0).couponAmount()).isEqualByComparingTo("89500");
        assertThat(flows.get(1).paymentDate()).isEqualTo(LocalDate.of(2025, 4, 1));
    }

    @Test
    void redemptionAdjustedBeforeTheLastCouponDateMergesTheFinalPeriods() {
        Bond bond = Bond.builder()
                .faceValue("1000")
                .couponRate("0.08")
                .issueDate(LocalDate.of(2025, 1, 18))
                .maturityDate(LocalDate.of(2025, 7, 20))
                .stubConvention(StubConvention.SHORT_LAST)
                .maturityBusinessDayConvention(BusinessDayConvention.PRECEDING)
                .accrueToAdjustedMaturity(true)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).singleElement().satisfies(flow -> {
            assertThat(flow.accrualStartDate()).isEqualTo(LocalDate.of(2025, 1, 18));
            assertThat(flow.accrualEndDate()).isEqualTo(LocalDate.of(2025, 7, 18));
            assertThat(flow.paymentDate()).isEqualTo(LocalDate.of(2025, 7, 18));
        });
    }

    @Test
    void settlementDateAddsBusinessDaysOnTheBondCalendar() {
        Bond bond = IndianCorporateBond.of(TEN_LAKH, new BigDecimal("0.09"),
                LocalDate.of(2024, 8, 14), LocalDate.of(2029, 8, 14));

        assertThat(bond.settlementDate(LocalDate.of(2025, 8, 14))).isEqualTo(LocalDate.of(2025, 8, 18));
    }

    @Test
    void exCouponDateCountsBusinessDaysBackFromTheCouponDate() {
        Bond bond = IndianCorporateBond.builder()
                .faceValue(TEN_LAKH)
                .couponRate("0.09")
                .issueDate(LocalDate.of(2024, 8, 18))
                .maturityDate(LocalDate.of(2029, 8, 18))
                .exCouponBusinessDays(3)
                .build();

        assertThat(bond.exCouponDate(LocalDate.of(2025, 8, 18))).isEqualTo(LocalDate.of(2025, 8, 12));
    }

    @Test
    void recordDateIsFifteenCalendarDaysBeforeTheCouponAndSettlementAfterItIsExCoupon() {
        Bond bond = IndianCorporateBond.of(TEN_LAKH, new BigDecimal("0.09"),
                LocalDate.of(2024, 9, 10), LocalDate.of(2029, 9, 10));

        assertThat(ExCouponDayType.recordDate(LocalDate.of(2025, 9, 10), 15, bond.calendar()))
                .isEqualTo(LocalDate.of(2025, 8, 26));
        assertThat(bond.exCouponDate(LocalDate.of(2025, 9, 10))).isEqualTo(LocalDate.of(2025, 8, 27));
    }

    @Test
    void recordDateOnAHolidayMovesToThePrecedingWorkingDay() {
        Bond bond = IndianCorporateBond.of(TEN_LAKH, new BigDecimal("0.09"),
                LocalDate.of(2024, 8, 30), LocalDate.of(2029, 8, 30));

        assertThat(ExCouponDayType.recordDate(LocalDate.of(2025, 8, 30), 15, bond.calendar()))
                .isEqualTo(LocalDate.of(2025, 8, 14));
        assertThat(bond.exCouponDate(LocalDate.of(2025, 8, 30))).isEqualTo(LocalDate.of(2025, 8, 15));
    }

    @Test
    void calendarDayWindowIsConfigurable() {
        Bond bond = IndianCorporateBond.builder()
                .faceValue(TEN_LAKH)
                .couponRate("0.09")
                .issueDate(LocalDate.of(2024, 9, 10))
                .maturityDate(LocalDate.of(2029, 9, 10))
                .exCouponCalendarDays(7)
                .build();

        assertThat(bond.exCouponDate(LocalDate.of(2025, 9, 10))).isEqualTo(LocalDate.of(2025, 9, 4));
    }

    @Test
    void zeroExCouponDaysMeansNoExCouponPeriod() {
        Bond bond = IndianCorporateBond.builder()
                .faceValue(TEN_LAKH)
                .couponRate("0.09")
                .issueDate(LocalDate.of(2024, 9, 10))
                .maturityDate(LocalDate.of(2029, 9, 10))
                .exCouponCalendarDays(0)
                .build();

        assertThat(bond.hasExCouponPeriod()).isFalse();
        assertThat(bond.exCouponDate(LocalDate.of(2025, 9, 10))).isEqualTo(LocalDate.of(2025, 9, 10));
    }
}
