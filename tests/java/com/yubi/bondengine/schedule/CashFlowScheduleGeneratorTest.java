package com.yubi.bondengine.schedule;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CashFlowScheduleGeneratorTest {

    private static final BigDecimal TOLERANCE = new BigDecimal("1e-30");

    private final CashFlowScheduleGenerator generator = new CashFlowScheduleGenerator();

    private static Bond.Builder semiAnnualFivePercent() {
        return Bond.builder()
                .faceValue("1000")
                .couponRate("0.05")
                .frequency(Frequency.SEMI_ANNUAL)
                .dayCount(DayCountConventions.ACT_ACT_ICMA);
    }

    private static BigDecimal ratio(long numerator, long denominator) {
        return Precision.ratio(numerator, denominator);
    }

    @Test
    void regularBondHasEqualCouponsAndPrincipalAtMaturity() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2026, 1, 15))
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).extracting(CashFlow::accrualEndDate).containsExactly(
                LocalDate.of(2024, 7, 15), LocalDate.of(2025, 1, 15),
                LocalDate.of(2025, 7, 15), LocalDate.of(2026, 1, 15));
        assertThat(flows).extracting(CashFlow::periodNumber).containsExactly(1, 2, 3, 4);
        assertThat(flows).allSatisfy(flow -> {
            assertThat(flow.yearFraction()).isEqualByComparingTo("0.5");
            assertThat(flow.couponAmount()).isEqualByComparingTo("25");
            assertThat(flow.stub()).isFalse();
        });
        assertThat(flows.get(3).principalAmount()).isEqualByComparingTo("1000");
        assertThat(flows.get(3).totalAmount()).isEqualByComparingTo("1025");
        assertThat(flows.subList(0, 3)).allSatisfy(flow -> assertThat(flow.principalAmount()).isZero());
    }

    @Test
    void shortFirstStubIsGeneratedBackwardFromMaturity() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 3, 1))
                .maturityDate(LocalDate.of(2026, 1, 15))
                .stubConvention(StubConvention.SHORT_FIRST)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).hasSize(4);
        CashFlow stub = flows.get(0);
        assertThat(stub.accrualStartDate()).isEqualTo(LocalDate.of(2024, 3, 1));
        assertThat(stub.accrualEndDate()).isEqualTo(LocalDate.of(2024, 7, 15));
        assertThat(stub.stub()).isTrue();
        assertThat(stub.yearFraction()).isCloseTo(ratio(136, 2 * 182), within(TOLERANCE));
        assertThat(stub.couponAmount()).isCloseTo(new BigDecimal("50").multiply(ratio(136, 2 * 182)), within(TOLERANCE));
        assertThat(flows.subList(1, 4)).noneMatch(CashFlow::stub);
    }

    @Test
    void longFirstStubMergesTheShortStubIntoTheNextPeriod() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 3, 1))
                .maturityDate(LocalDate.of(2026, 1, 15))
                .stubConvention(StubConvention.LONG_FIRST)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).hasSize(3);
        CashFlow stub = flows.get(0);
        assertThat(stub.accrualStartDate()).isEqualTo(LocalDate.of(2024, 3, 1));
        assertThat(stub.accrualEndDate()).isEqualTo(LocalDate.of(2025, 1, 15));
        assertThat(stub.stub()).isTrue();
        assertThat(stub.yearFraction()).isCloseTo(ratio(136, 2 * 182).add(new BigDecimal("0.5")), within(TOLERANCE));
    }

    @Test
    void shortLastStubIsGeneratedForwardFromIssue() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2025, 12, 1))
                .stubConvention(StubConvention.SHORT_LAST)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).extracting(CashFlow::accrualEndDate).containsExactly(
                LocalDate.of(2024, 7, 15), LocalDate.of(2025, 1, 15),
                LocalDate.of(2025, 7, 15), LocalDate.of(2025, 12, 1));
        CashFlow stub = flows.get(3);
        assertThat(stub.stub()).isTrue();
        assertThat(stub.yearFraction()).isCloseTo(ratio(139, 2 * 184), within(TOLERANCE));
        assertThat(stub.principalAmount()).isEqualByComparingTo("1000");
    }

    @Test
    void longLastStubMergesTheShortStubIntoThePreviousPeriod() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2025, 12, 1))
                .stubConvention(StubConvention.LONG_LAST)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).hasSize(3);
        CashFlow stub = flows.get(2);
        assertThat(stub.accrualStartDate()).isEqualTo(LocalDate.of(2025, 1, 15));
        assertThat(stub.yearFraction()).isCloseTo(new BigDecimal("0.5").add(ratio(139, 2 * 184)), within(TOLERANCE));
    }

    @Test
    void bondShorterThanOnePeriodHasASingleStubWithPrincipal() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2025, 1, 1))
                .maturityDate(LocalDate.of(2025, 3, 1))
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).singleElement().satisfies(flow -> {
            assertThat(flow.stub()).isTrue();
            assertThat(flow.principalAmount()).isEqualByComparingTo("1000");
            assertThat(flow.yearFraction()).isCloseTo(ratio(59, 2 * 181), within(TOLERANCE));
        });
    }

    @Test
    void endOfMonthRuleKeepsFebruaryMaturityOnMonthEnds() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 8, 31))
                .maturityDate(LocalDate.of(2026, 2, 28))
                .endOfMonth(true)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).extracting(CashFlow::accrualEndDate).containsExactly(
                LocalDate.of(2025, 2, 28), LocalDate.of(2025, 8, 31), LocalDate.of(2026, 2, 28));
        assertThat(flows).noneMatch(CashFlow::stub);
    }

    @Test
    void withoutEndOfMonthRuleFebruaryMaturityRollsToThe28th() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 8, 31))
                .maturityDate(LocalDate.of(2026, 2, 28))
                .endOfMonth(false)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).extracting(CashFlow::accrualEndDate).containsExactly(
                LocalDate.of(2025, 2, 28), LocalDate.of(2025, 8, 28), LocalDate.of(2026, 2, 28));
        assertThat(flows.get(0).stub()).isTrue();
    }

    @Test
    void issueOnMonthEndWithEndOfMonthRuleIsRegular() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 1, 31))
                .maturityDate(LocalDate.of(2025, 7, 31))
                .endOfMonth(true)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).extracting(CashFlow::accrualStartDate).containsExactly(
                LocalDate.of(2024, 1, 31), LocalDate.of(2024, 7, 31), LocalDate.of(2025, 1, 31));
        assertThat(flows).noneMatch(CashFlow::stub);
    }

    @Test
    void issueOnMonthEndAgainstThirtiethMaturityCreatesShortStub() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 1, 31))
                .maturityDate(LocalDate.of(2025, 7, 30))
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows.get(0).accrualStartDate()).isEqualTo(LocalDate.of(2024, 1, 31));
        assertThat(flows.get(0).accrualEndDate()).isEqualTo(LocalDate.of(2024, 7, 30));
        assertThat(flows.get(0).stub()).isTrue();
        assertThat(flows.get(0).yearFraction()).isCloseTo(ratio(181, 2 * 182), within(TOLERANCE));
    }

    @Test
    void maturityOnNseHolidayPaysOnNextBusinessDayButAccruesToMaturity() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2023, 8, 15))
                .maturityDate(LocalDate.of(2025, 8, 15))
                .calendar(HolidayCalendars.nse())
                .businessDayConvention(BusinessDayConvention.FOLLOWING)
                .build();

        CashFlow last = generator.generate(bond).getLast();

        assertThat(last.accrualEndDate()).isEqualTo(LocalDate.of(2025, 8, 15));
        assertThat(last.paymentDate()).isEqualTo(LocalDate.of(2025, 8, 18));
        assertThat(last.yearFraction()).isEqualByComparingTo("0.5");
    }

    @Test
    void maturityOnMonthEndWeekendUsesModifiedFollowing() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 11, 30))
                .maturityDate(LocalDate.of(2025, 5, 31))
                .endOfMonth(true)
                .businessDayConvention(BusinessDayConvention.MODIFIED_FOLLOWING)
                .build();

        CashFlow last = generator.generate(bond).getLast();

        assertThat(last.accrualEndDate()).isEqualTo(LocalDate.of(2025, 5, 31));
        assertThat(last.paymentDate()).isEqualTo(LocalDate.of(2025, 5, 30));
    }

    @Test
    void oneDayFinalStubOverAWeekendSharesItsPaymentDateWithThePreviousCoupon() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2025, 1, 19))
                .maturityDate(LocalDate.of(2025, 7, 20))
                .stubConvention(StubConvention.SHORT_LAST)
                .businessDayConvention(BusinessDayConvention.FOLLOWING)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).extracting(CashFlow::accrualEndDate)
                .containsExactly(LocalDate.of(2025, 7, 19), LocalDate.of(2025, 7, 20));
        assertThat(flows).extracting(CashFlow::paymentDate)
                .containsExactly(LocalDate.of(2025, 7, 21), LocalDate.of(2025, 7, 21));
    }

    @Test
    void noCouponIsPaidAfterTheRedemptionDate() {
        Bond bond = semiAnnualFivePercent()
                .frequency(Frequency.MONTHLY)
                .issueDate(LocalDate.of(2000, 1, 3))
                .maturityDate(LocalDate.of(2000, 6, 4))
                .stubConvention(StubConvention.SHORT_LAST)
                .couponBusinessDayConvention(BusinessDayConvention.FOLLOWING)
                .maturityBusinessDayConvention(BusinessDayConvention.UNADJUSTED)
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows.get(flows.size() - 2).accrualEndDate()).isEqualTo(LocalDate.of(2000, 6, 3));
        assertThat(flows.get(flows.size() - 2).paymentDate()).isEqualTo(LocalDate.of(2000, 6, 4));
        assertThat(flows.getLast().paymentDate()).isEqualTo(LocalDate.of(2000, 6, 4));
    }

    @Test
    void unadjustedConventionPaysOnHolidays() {
        Bond bond = semiAnnualFivePercent()
                .issueDate(LocalDate.of(2024, 11, 30))
                .maturityDate(LocalDate.of(2025, 5, 31))
                .businessDayConvention(BusinessDayConvention.UNADJUSTED)
                .build();

        assertThat(generator.generate(bond).getLast().paymentDate()).isEqualTo(LocalDate.of(2025, 5, 31));
    }

    @Test
    void thirty360RegularCouponsAreExactFractionsOfTheAnnualCoupon() {
        Bond bond = semiAnnualFivePercent()
                .dayCount(DayCountConventions.THIRTY_360_US)
                .frequency(Frequency.QUARTERLY)
                .issueDate(LocalDate.of(2024, 2, 15))
                .maturityDate(LocalDate.of(2027, 2, 15))
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).hasSize(12);
        assertThat(flows).allSatisfy(flow -> assertThat(flow.couponAmount()).isEqualByComparingTo("12.5"));
    }

    @Test
    void actual360CouponsVaryWithPeriodLength() {
        Bond bond = semiAnnualFivePercent()
                .dayCount(DayCountConventions.ACT_360)
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2025, 1, 15))
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows.get(0).couponAmount()).isCloseTo(new BigDecimal("50").multiply(ratio(182, 360)), within(TOLERANCE));
        assertThat(flows.get(1).couponAmount()).isCloseTo(new BigDecimal("50").multiply(ratio(184, 360)), within(TOLERANCE));
    }

    @Test
    void zeroCouponBondPaysOnlyPrincipal() {
        Bond bond = semiAnnualFivePercent()
                .couponRate("0")
                .frequency(Frequency.ANNUAL)
                .issueDate(LocalDate.of(2024, 6, 1))
                .maturityDate(LocalDate.of(2029, 6, 1))
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).hasSize(5);
        assertThat(flows).allSatisfy(flow -> assertThat(flow.couponAmount()).isZero());
        assertThat(flows.getLast().totalAmount()).isEqualByComparingTo("1000");
    }

    @Test
    void monthlyThirtyYearBondHasNoDayOfMonthDrift() {
        Bond bond = semiAnnualFivePercent()
                .frequency(Frequency.MONTHLY)
                .issueDate(LocalDate.of(2025, 1, 31))
                .maturityDate(LocalDate.of(2055, 1, 31))
                .build();

        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).hasSize(360);
        assertThat(flows).noneMatch(CashFlow::stub);
        assertThat(flows).filteredOn(flow -> flow.accrualEndDate().lengthOfMonth() == 31)
                .allSatisfy(flow -> assertThat(flow.accrualEndDate().getDayOfMonth()).isEqualTo(31));
    }
}
