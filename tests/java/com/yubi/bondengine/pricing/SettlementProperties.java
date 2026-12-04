package com.yubi.bondengine.pricing;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendar;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConvention;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.domain.ExCouponDayType;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import com.yubi.bondengine.time.Frequency;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.time.api.Dates;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

class SettlementProperties {

    private static final CashFlowScheduleGenerator SCHEDULES = new CashFlowScheduleGenerator();
    private static final List<BondPricer> PRICERS = List.of(
            new BondPricer(),
            new BondPricer(PricingConventions.DEFAULT.withDiscountDateMode(DiscountDateMode.ACTUAL_PAYMENT)));

    private record Conventions(BusinessDayConvention coupon, BusinessDayConvention maturity, HolidayCalendar calendar,
                               boolean accrueToAdjustedMaturity, ExCouponDayType exCouponDayType, int exCouponDays) {
    }

    private record Shape(Frequency frequency, DayCountConvention dayCount, boolean endOfMonth, StubConvention stub) {
    }

    private record Scenario(Bond bond, LocalDate settlement, BigDecimal yield) {
    }

    @Provide
    Arbitrary<Scenario> anyValidBondAndSettlement() {
        Arbitrary<Conventions> conventions = Combinators.combine(
                Arbitraries.of(BusinessDayConvention.class),
                Arbitraries.of(BusinessDayConvention.class),
                Arbitraries.of(HolidayCalendars.all()),
                Arbitraries.of(true, false),
                Arbitraries.of(ExCouponDayType.class),
                Arbitraries.integers().between(0, 20)).as(Conventions::new);
        Arbitrary<Shape> shapes = Combinators.combine(
                Arbitraries.of(Frequency.class),
                Arbitraries.of(DayCountConventions.all()),
                Arbitraries.of(true, false),
                Arbitraries.of(StubConvention.class)).as(Shape::new);
        Arbitrary<LocalDate> issues = Dates.dates().between(LocalDate.of(2018, 1, 1), LocalDate.of(2032, 12, 31));
        Arbitrary<Integer> tenorMonths = Arbitraries.integers().between(0, 120);
        Arbitrary<Integer> oddDays = Arbitraries.integers().between(0, 40);
        Arbitrary<Integer> settlementRule = Arbitraries.integers().between(0, 4);
        Arbitrary<Integer> pick = Arbitraries.integers().between(0, 999_999);
        Arbitrary<BigDecimal> yields = Arbitraries.bigDecimals().between(new BigDecimal("-0.02"), new BigDecimal("0.30")).ofScale(6);
        return Combinators.combine(conventions, shapes, issues, tenorMonths, oddDays, settlementRule, pick, yields)
                .as(SettlementProperties::scenario)
                .filter(Objects::nonNull);
    }

    private static Scenario scenario(Conventions c, Shape shape, LocalDate issue, int months, int days, int rule,
                                     int pick, BigDecimal yield) {
        LocalDate maturity = issue.plusMonths(months).plusDays(days);
        Bond bond;
        try {
            bond = Bond.builder()
                    .faceValue("1000")
                    .couponRate("0.0725")
                    .frequency(shape.frequency())
                    .dayCount(shape.dayCount())
                    .endOfMonth(shape.endOfMonth())
                    .stubConvention(shape.stub())
                    .couponBusinessDayConvention(c.coupon())
                    .maturityBusinessDayConvention(c.maturity())
                    .calendar(c.calendar())
                    .accrueToAdjustedMaturity(c.accrueToAdjustedMaturity())
                    .exCouponDays(c.exCouponDays(), c.exCouponDayType())
                    .issueDate(issue)
                    .maturityDate(maturity)
                    .build();
        } catch (IllegalArgumentException invalidTerms) {
            return null;
        }
        List<CashFlow> schedule = SCHEDULES.scheduleFor(bond);
        LocalDate lastAccrual = schedule.getLast().accrualEndDate();
        LocalDate redemptionPayment = schedule.getLast().paymentDate();
        LocalDate lastDay = lastAccrual.isBefore(redemptionPayment) ? lastAccrual : redemptionPayment;
        CashFlow flow = schedule.get(pick % schedule.size());
        LocalDate settlement = switch (rule) {
            case 0 -> flow.paymentDate();
            case 1 -> flow.paymentDate().minusDays(1);
            case 2 -> flow.accrualEndDate().minusDays(1);
            case 3 -> lastDay.minusDays(1);
            default -> issue.plusDays(ChronoUnit.DAYS.between(issue, lastDay) * pick / 1_000_000L);
        };
        if (settlement.isBefore(issue) || !settlement.isBefore(lastDay)) {
            return null;
        }
        return new Scenario(bond, settlement, yield);
    }

    @Property
    void everyValidBondSettlingBeforeMaturityPricesInBothDiscountModes(
            @ForAll("anyValidBondAndSettlement") Scenario scenario) {
        for (BondPricer pricer : PRICERS) {
            PricingResult result = pricer.priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

            assertThat(result.dirtyPrice()).isPositive();
            assertThat(result.cleanPrice().add(result.accruedInterest())).isEqualByComparingTo(result.dirtyPrice());
            assertThat(result.cashFlows())
                    .filteredOn(flow -> !flow.paymentDate().isAfter(scenario.settlement()))
                    .allSatisfy(flow -> assertThat(flow.couponAmount()).isZero());
            assertThat(result.cashFlows())
                    .filteredOn(flow -> !flow.paymentDate().isAfter(scenario.settlement()))
                    .allSatisfy(flow -> assertThat(flow.principalAmount()).isZero());
        }
    }
}
