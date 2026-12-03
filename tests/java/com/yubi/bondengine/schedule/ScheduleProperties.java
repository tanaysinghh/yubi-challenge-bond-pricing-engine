package com.yubi.bondengine.schedule;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendar;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.AccrualPeriod;
import com.yubi.bondengine.daycount.DayCountConvention;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;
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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ScheduleProperties {

    private static final BigDecimal EXACT = new BigDecimal("1e-25");

    private static final Map<DayCountConvention, Double> TENOR_DRIFT_DAYS_PER_YEAR = Map.of(
            DayCountConventions.ACT_ACT_ICMA, 0.0,
            DayCountConventions.ACT_ACT_SEBI, 1.0,
            DayCountConventions.THIRTY_360_EUROPEAN, 0.0,
            DayCountConventions.THIRTY_360_US, 3.0,
            DayCountConventions.ACT_365_FIXED, 0.25,
            DayCountConventions.ACT_360, 5.25);

    private final CashFlowScheduleGenerator generator = new CashFlowScheduleGenerator();

    private record Adjustments(BusinessDayConvention coupon, BusinessDayConvention maturity,
                               boolean accrueToAdjustedMaturity) {
    }

    private record Terms(Frequency frequency, boolean endOfMonth, Adjustments adjustments,
                         HolidayCalendar calendar, DayCountConvention dayCount, BigDecimal faceValue,
                         BigDecimal couponRate) {

        Terms withoutRedemptionAdjustment() {
            return new Terms(frequency, endOfMonth,
                    new Adjustments(adjustments.coupon(), adjustments.coupon(), false),
                    calendar, dayCount, faceValue, couponRate);
        }
    }

    private record RegularBond(Bond bond, int periods) {
    }

    @Provide
    Arbitrary<Terms> terms() {
        Arbitrary<BigDecimal> faceValues = Arbitraries.bigDecimals()
                .between(new BigDecimal("1"), new BigDecimal("1000000000")).ofScale(2);
        Arbitrary<BigDecimal> couponRates = Arbitraries.bigDecimals()
                .between(BigDecimal.ZERO, new BigDecimal("0.25")).ofScale(6);
        return Combinators.combine(
                Arbitraries.of(Frequency.class),
                Arbitraries.of(true, false),
                adjustments(),
                Arbitraries.of(HolidayCalendars.WEEKENDS, HolidayCalendars.nse()),
                Arbitraries.of(DayCountConventions.all()),
                faceValues,
                couponRates).as(Terms::new);
    }

    private static Arbitrary<Adjustments> adjustments() {
        Arbitrary<Adjustments> uniform = Arbitraries.of(BusinessDayConvention.class)
                .map(convention -> new Adjustments(convention, convention, false));
        Arbitrary<Adjustments> sebiStyle = Combinators.combine(
                        Arbitraries.of(BusinessDayConvention.class),
                        Arbitraries.of(BusinessDayConvention.class))
                .as((coupon, maturity) -> new Adjustments(coupon, maturity, true));
        return Arbitraries.oneOf(uniform, sebiStyle);
    }

    @Provide
    Arbitrary<Bond> bonds() {
        Arbitrary<LocalDate> issueDates = Dates.dates().between(LocalDate.of(2000, 1, 1), LocalDate.of(2045, 12, 31));
        Arbitrary<Integer> tenorMonths = Arbitraries.integers().between(0, 480);
        Arbitrary<Integer> extraDays = Arbitraries.integers().between(0, 45);
        return Combinators.combine(terms(), issueDates, tenorMonths, extraDays, Arbitraries.of(StubConvention.class))
                .as((terms, issue, months, days, stub) -> {
                    LocalDate candidate = issue.plusMonths(months).plusDays(days);
                    LocalDate maturity = candidate.isAfter(issue) ? candidate : issue.plusDays(1);
                    LocalDate redemption = terms.adjustments().maturity().adjust(maturity, terms.calendar());
                    Terms valid = redemption.isAfter(issue) ? terms : terms.withoutRedemptionAdjustment();
                    return bond(valid, issue, maturity, stub);
                });
    }

    @Provide
    Arbitrary<RegularBond> regularBonds() {
        Arbitrary<LocalDate> anchors = Dates.dates().between(LocalDate.of(2000, 1, 1), LocalDate.of(2060, 12, 31));
        Arbitrary<Integer> periodCounts = Arbitraries.integers().between(1, 120);
        return Combinators.combine(terms(), anchors, periodCounts, Arbitraries.of(StubConvention.class))
                .as((terms, anchor, periods, stub) -> {
                    CouponCycle cycle = new CouponCycle(anchor, terms.frequency(), terms.endOfMonth());
                    Terms regular = terms.withoutRedemptionAdjustment();
                    Bond bond = stub.generatedBackwardFromMaturity()
                            ? bond(regular, cycle.dateAt(-periods), cycle.dateAt(0), stub)
                            : bond(regular, cycle.dateAt(0), cycle.dateAt(periods), stub);
                    return new RegularBond(bond, periods);
                });
    }

    @Property
    void accrualDatesAreContiguousAndStrictlyIncreasing(@ForAll("bonds") Bond bond) {
        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows).isNotEmpty();
        assertThat(flows.getFirst().accrualStartDate()).isEqualTo(bond.issueDate());
        assertThat(flows.getLast().accrualEndDate())
                .isEqualTo(bond.accrueToAdjustedMaturity() ? bond.redemptionDate() : bond.maturityDate());
        for (int i = 0; i < flows.size(); i++) {
            CashFlow flow = flows.get(i);
            assertThat(flow.periodNumber()).isEqualTo(i + 1);
            assertThat(flow.accrualEndDate()).isAfter(flow.accrualStartDate());
            if (i > 0) {
                assertThat(flow.accrualStartDate()).isEqualTo(flows.get(i - 1).accrualEndDate());
            }
        }
    }

    @Property
    void paymentDatesNeverGoBackwards(@ForAll("bonds") Bond bond) {
        List<CashFlow> flows = generator.generate(bond);

        for (int i = 1; i < flows.size(); i++) {
            assertThat(flows.get(i).paymentDate()).isAfterOrEqualTo(flows.get(i - 1).paymentDate());
        }
    }

    @Property
    void regularBondPaymentDatesAreStrictlyIncreasing(@ForAll("regularBonds") RegularBond regular) {
        List<CashFlow> flows = generator.generate(regular.bond());

        for (int i = 1; i < flows.size(); i++) {
            assertThat(flows.get(i).paymentDate()).isAfter(flows.get(i - 1).paymentDate());
        }
    }

    @Property
    void onlyTheFinalCashFlowCarriesPrincipal(@ForAll("bonds") Bond bond) {
        List<CashFlow> flows = generator.generate(bond);

        assertThat(flows.getLast().principalAmount()).isEqualByComparingTo(bond.faceValue());
        assertThat(flows.subList(0, flows.size() - 1))
                .allSatisfy(flow -> assertThat(flow.principalAmount()).isZero());
    }

    @Property
    void everyAdjustedPaymentDateIsABusinessDay(@ForAll("bonds") Bond bond) {
        List<CashFlow> flows = generator.generate(bond);

        LocalDate redemption = flows.getLast().paymentDate();
        assertThat(redemption).isEqualTo(bond.maturityBusinessDayConvention().adjust(bond.maturityDate(), bond.calendar()));
        for (CashFlow flow : flows.subList(0, flows.size() - 1)) {
            LocalDate adjusted = bond.couponBusinessDayConvention().adjust(flow.accrualEndDate(), bond.calendar());
            assertThat(flow.paymentDate()).isEqualTo(adjusted.isBefore(redemption) ? adjusted : redemption);
            if (bond.couponBusinessDayConvention() != BusinessDayConvention.UNADJUSTED) {
                assertThat(bond.calendar().isBusinessDay(flow.paymentDate())
                        || flow.paymentDate().equals(redemption)).isTrue();
            }
        }
        if (bond.maturityBusinessDayConvention() != BusinessDayConvention.UNADJUSTED) {
            assertThat(bond.calendar().isBusinessDay(redemption)).isTrue();
        }
    }

    @Property
    void couponIsFaceTimesRateTimesYearFraction(@ForAll("bonds") Bond bond) {
        for (CashFlow flow : generator.generate(bond)) {
            BigDecimal expected = bond.faceValue().multiply(bond.couponRate()).multiply(flow.yearFraction());
            assertThat(flow.couponAmount()).isCloseTo(expected, within(new BigDecimal("1e-20")));
        }
    }

    @Property
    void atMostOneStubAndOnlyAtTheConfiguredEnd(@ForAll("bonds") Bond bond) {
        if (bond.accrueToAdjustedMaturity()) {
            return;
        }
        List<CashFlow> flows = generator.generate(bond);

        List<CashFlow> stubs = flows.stream().filter(CashFlow::stub).toList();
        assertThat(stubs).hasSizeLessThanOrEqualTo(1);
        if (!stubs.isEmpty()) {
            CashFlow expectedStub = bond.stubConvention().generatedBackwardFromMaturity() ? flows.getFirst() : flows.getLast();
            assertThat(stubs.getFirst()).isEqualTo(expectedStub);
        }
    }

    @Property
    void yearFractionsAddUpToTheWholeLifeForAdditiveConventions(@ForAll("bonds") Bond bond) {
        DayCountConvention dayCount = bond.dayCount();
        if (dayCount == DayCountConventions.THIRTY_360_US) {
            return;
        }

        List<CashFlow> flows = generator.generate(bond);
        BigDecimal sum = sumOfYearFractions(flows);
        BigDecimal whole = dayCount.yearFraction(
                AccrualPeriod.of(bond.issueDate(), flows.getLast().accrualEndDate(), bond.couponCycle()));

        assertThat(sum).isCloseTo(whole, within(EXACT));
    }

    @Property
    void regularBondYearFractionsSumToTheTenor(@ForAll("regularBonds") RegularBond regular) {
        Bond bond = regular.bond();
        List<CashFlow> flows = generator.generate(bond);
        BigDecimal tenorYears = Precision.ratio(regular.periods(), bond.frequency().paymentsPerYear());
        double years = tenorYears.doubleValue();
        double driftDays = TENOR_DRIFT_DAYS_PER_YEAR.get(bond.dayCount()) * Math.ceil(years) + 3.0;
        BigDecimal tolerance = bond.dayCount() == DayCountConventions.ACT_ACT_ICMA
                ? EXACT
                : BigDecimal.valueOf(driftDays / 360.0);

        assertThat(flows).hasSize(regular.periods());
        assertThat(flows).noneMatch(CashFlow::stub);
        assertThat(sumOfYearFractions(flows)).isCloseTo(tenorYears, within(tolerance));
    }

    @Property
    void endOfMonthBondsPayOnMonthEnds(@ForAll("regularBonds") RegularBond regular) {
        Bond bond = regular.bond();
        if (!bond.couponCycle().endOfMonthApplies()) {
            return;
        }

        assertThat(generator.generate(bond))
                .allSatisfy(flow -> assertThat(CouponCycle.isMonthEnd(flow.accrualEndDate())).isTrue());
    }

    private static Bond bond(Terms terms, LocalDate issue, LocalDate maturity, StubConvention stub) {
        return Bond.builder()
                .faceValue(terms.faceValue())
                .couponRate(terms.couponRate())
                .frequency(terms.frequency())
                .issueDate(issue)
                .maturityDate(maturity)
                .dayCount(terms.dayCount())
                .couponBusinessDayConvention(terms.adjustments().coupon())
                .maturityBusinessDayConvention(terms.adjustments().maturity())
                .accrueToAdjustedMaturity(terms.adjustments().accrueToAdjustedMaturity())
                .calendar(terms.calendar())
                .endOfMonth(terms.endOfMonth())
                .stubConvention(stub)
                .build();
    }

    private static BigDecimal sumOfYearFractions(List<CashFlow> flows) {
        return flows.stream().map(CashFlow::yearFraction).reduce(BigDecimal.ZERO, Precision::add);
    }
}
