package com.yubi.bondengine.pricing;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.daycount.DayCountConvention;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;
import com.yubi.bondengine.time.Frequency;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tag;
import net.jqwik.time.api.Dates;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@Tag("heavy")
class PricingProperties {

    private static final BigDecimal YIELD_ROUND_TRIP_TOLERANCE = new BigDecimal("1e-12");
    private static final BigDecimal PRICE_ROUND_TRIP_RELATIVE_TOLERANCE = new BigDecimal("1e-15");

    private final BondPricer simpleFinalPeriod = new BondPricer();
    private final BondPricer compoundedFinalPeriod =
            new BondPricer(PricingConventions.DEFAULT.withSimpleInterestInFinalPeriod(false));

    private record Terms(Frequency frequency, DayCountConvention dayCount, boolean endOfMonth,
                         StubConvention stub, int exCouponDays) {
    }

    private record Scenario(Bond bond, LocalDate settlement, BigDecimal yield, boolean simpleFinalPeriod) {
    }

    private record ParScenario(Bond bond, LocalDate settlement) {
    }

    private final BondPricer actualPayment =
            new BondPricer(PricingConventions.DEFAULT.withDiscountDateMode(DiscountDateMode.ACTUAL_PAYMENT));

    private BondPricer pricer(Scenario scenario) {
        return scenario.simpleFinalPeriod() ? simpleFinalPeriod : compoundedFinalPeriod;
    }

    @Provide
    Arbitrary<Scenario> scenarios() {
        Arbitrary<Terms> terms = Combinators.combine(
                Arbitraries.of(Frequency.class),
                Arbitraries.of(DayCountConventions.all()),
                Arbitraries.of(true, false),
                Arbitraries.of(StubConvention.class),
                Arbitraries.integers().between(0, 10)).as(Terms::new);
        Arbitrary<LocalDate> issues = Dates.dates().between(LocalDate.of(2000, 1, 1), LocalDate.of(2040, 12, 31));
        Arbitrary<Integer> tenorMonths = Arbitraries.integers().between(1, 360);
        Arbitrary<BigDecimal> coupons = Arbitraries.bigDecimals().between(BigDecimal.ZERO, new BigDecimal("0.15")).ofScale(4);
        Arbitrary<BigDecimal> faces = Arbitraries.bigDecimals().between(new BigDecimal("100"), new BigDecimal("10000000")).ofScale(2);
        Arbitrary<Integer> settlementFractions = Arbitraries.integers().between(0, 999_999);
        Arbitrary<BigDecimal> yields = Arbitraries.bigDecimals().between(new BigDecimal("-0.02"), new BigDecimal("0.30")).ofScale(6);
        return Combinators.combine(terms, issues, tenorMonths, coupons, faces, settlementFractions, yields,
                        Arbitraries.of(true, false))
                .as((t, issue, months, coupon, face, fraction, yield, simple) -> {
                    LocalDate maturity = issue.plusMonths(months);
                    Bond bond = Bond.builder()
                            .faceValue(face)
                            .couponRate(coupon)
                            .frequency(t.frequency())
                            .dayCount(t.dayCount())
                            .endOfMonth(t.endOfMonth())
                            .stubConvention(t.stub())
                            .exCouponBusinessDays(t.exCouponDays())
                            .issueDate(issue)
                            .maturityDate(maturity)
                            .build();
                    long lifeDays = ChronoUnit.DAYS.between(issue, maturity);
                    LocalDate settlement = issue.plusDays(lifeDays * fraction / 1_000_000L);
                    return new Scenario(bond, settlement, yield, simple);
                });
    }

    @Provide
    Arbitrary<ParScenario> parScenarios() {
        Arbitrary<LocalDate> maturities = Dates.dates().between(LocalDate.of(2010, 1, 1), LocalDate.of(2070, 12, 31));
        Arbitrary<Integer> periodCounts = Arbitraries.integers().between(1, 120);
        Arbitrary<BigDecimal> coupons = Arbitraries.bigDecimals().between(new BigDecimal("0.001"), new BigDecimal("0.15")).ofScale(4);
        Arbitrary<Integer> settlementIndexes = Arbitraries.integers().between(0, 10_000);
        Arbitrary<Boolean> sebi = Arbitraries.of(true, false);
        return Combinators.combine(maturities, Arbitraries.of(Frequency.class), periodCounts, coupons,
                        Arbitraries.of(true, false), settlementIndexes, sebi)
                .as((maturity, frequency, periods, coupon, eom, index, useSebi) -> {
                    Frequency effectiveFrequency = useSebi ? Frequency.ANNUAL : frequency;
                    CouponCycle cycle = new CouponCycle(maturity, effectiveFrequency, eom);
                    Bond bond = Bond.builder()
                            .faceValue("1000")
                            .couponRate(coupon)
                            .frequency(effectiveFrequency)
                            .dayCount(useSebi ? DayCountConventions.ACT_ACT_SEBI : DayCountConventions.ACT_ACT_ICMA)
                            .endOfMonth(eom)
                            .issueDate(cycle.dateAt(-periods))
                            .maturityDate(cycle.dateAt(0))
                            .build();
                    return new ParScenario(bond, cycle.dateAt(-periods + index % periods));
                });
    }

    @Property
    void yieldSurvivesPriceThenSolve(@ForAll("scenarios") Scenario scenario) {
        BondPricer pricer = pricer(scenario);
        PricingResult priced = pricer.priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

        PricingResult solved = pricer.priceFromCleanPrice(
                scenario.bond(), scenario.settlement(), priced.cleanPrice(), PriceBasis.AMOUNT);

        assertThat(solved.yieldToMaturity()).isCloseTo(scenario.yield(), within(YIELD_ROUND_TRIP_TOLERANCE));
    }

    @Property
    void priceSurvivesSolveThenPrice(@ForAll("scenarios") Scenario scenario,
                                     @ForAll("priceShocks") BigDecimal shock) {
        BondPricer pricer = pricer(scenario);
        BigDecimal clean = pricer.priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield())
                .cleanPrice().multiply(shock);
        PricingResult solved;
        try {
            solved = pricer.priceFromCleanPrice(scenario.bond(), scenario.settlement(), clean, PriceBasis.AMOUNT);
        } catch (YieldNotFoundException unattainable) {
            Assume.that(false);
            return;
        }

        PricingResult repriced = pricer.priceFromYield(scenario.bond(), scenario.settlement(), solved.yieldToMaturity());

        BigDecimal scale = clean.abs().max(BigDecimal.ONE);
        assertThat(repriced.cleanPrice().subtract(clean).abs())
                .isLessThanOrEqualTo(scale.multiply(PRICE_ROUND_TRIP_RELATIVE_TOLERANCE));
    }

    @Provide
    Arbitrary<BigDecimal> priceShocks() {
        return Arbitraries.bigDecimals().between(new BigDecimal("0.9"), new BigDecimal("1.1")).ofScale(6);
    }

    @Property
    void priceStrictlyDecreasesAsYieldRises(@ForAll("scenarios") Scenario scenario,
                                            @ForAll("yieldIncrements") BigDecimal increment) {
        BondPricer pricer = pricer(scenario);
        BigDecimal lower = pricer.priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield()).dirtyPrice();
        BigDecimal higher = pricer.priceFromYield(scenario.bond(), scenario.settlement(),
                scenario.yield().add(increment)).dirtyPrice();

        assertThat(higher).isLessThan(lower);
    }

    @Provide
    Arbitrary<BigDecimal> yieldIncrements() {
        return Arbitraries.bigDecimals().between(new BigDecimal("0.000001"), new BigDecimal("0.2")).ofScale(6);
    }

    @Property
    void cleanPlusAccruedIsExactlyDirty(@ForAll("scenarios") Scenario scenario) {
        PricingResult result = pricer(scenario).priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

        assertThat(result.cleanPrice().add(result.accruedInterest())).isEqualByComparingTo(result.dirtyPrice());
    }

    @Property
    void convexityIsPositiveForOptionFreeBonds(@ForAll("scenarios") Scenario scenario) {
        PricingResult result = pricer(scenario).priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

        assertThat(result.convexity()).isPositive();
        assertThat(result.modifiedDuration()).isPositive();
        assertThat(result.dv01()).isPositive();
    }

    @Property
    void analyticDurationMatchesBumpAndReprice(@ForAll("scenarios") Scenario scenario) {
        PricingResult result = pricer(scenario).priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

        BigDecimal scale = result.modifiedDuration().max(BigDecimal.ONE);
        assertThat(result.effectiveDuration().subtract(result.modifiedDuration()).abs())
                .isLessThanOrEqualTo(scale.multiply(new BigDecimal("1e-4")));
        BigDecimal convexityScale = result.convexity().max(BigDecimal.ONE);
        assertThat(result.effectiveConvexity().subtract(result.convexity()).abs())
                .isLessThanOrEqualTo(convexityScale.multiply(new BigDecimal("1e-3")));
    }

    @Property
    void bondAtItsCouponRateOnACouponDateIsPricedAtPar(@ForAll("parScenarios") ParScenario scenario) {
        PricingResult result = simpleFinalPeriod.priceFromYield(
                scenario.bond(), scenario.settlement(), scenario.bond().couponRate());

        assertThat(result.accruedInterest()).isEqualByComparingTo("0");
        assertThat(result.dirtyPrice()).isCloseTo(scenario.bond().faceValue(), within(new BigDecimal("1e-24")));
    }

    @Property
    void macaulayDurationNeverExceedsTimeToFinalCashFlow(@ForAll("scenarios") Scenario scenario) {
        DiscountSchedule schedule = pricer(scenario).discountSchedule(scenario.bond(), scenario.settlement());
        PricingResult result = pricer(scenario).priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

        assertThat(result.macaulayDuration()).isPositive();
        assertThat(result.macaulayDuration())
                .isLessThanOrEqualTo(schedule.yearsToFinalCashFlow().add(new BigDecimal("1e-25")));
        assertThat(Precision.subtract(result.dirtyPrice(), schedule.price(scenario.yield()))).isZero();
    }

    @Property
    void actualPaymentDiscountingRoundTripsTheYield(@ForAll("scenarios") Scenario scenario) {
        PricingResult priced = actualPayment.priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

        PricingResult solved = actualPayment.priceFromCleanPrice(
                scenario.bond(), scenario.settlement(), priced.cleanPrice(), PriceBasis.AMOUNT);

        assertThat(solved.yieldToMaturity()).isCloseTo(scenario.yield(), within(YIELD_ROUND_TRIP_TOLERANCE));
    }

    @Property
    void actualPaymentEqualsScheduledWhenNoPaymentDateMoves(@ForAll("scenarios") Scenario scenario) {
        Bond b = scenario.bond();
        Bond unadjusted = new Bond(b.faceValue(), b.couponRate(), b.frequency(), b.issueDate(), b.maturityDate(),
                b.dayCount(), BusinessDayConvention.UNADJUSTED, BusinessDayConvention.UNADJUSTED, b.calendar(),
                b.endOfMonth(), b.settlementLagDays(), b.stubConvention(), b.exCouponDays(), b.exCouponDayType(),
                false);

        PricingResult scheduled = simpleFinalPeriod.priceFromYield(unadjusted, scenario.settlement(), scenario.yield());
        PricingResult paid = actualPayment.priceFromYield(unadjusted, scenario.settlement(), scenario.yield());

        assertThat(paid).isEqualTo(scheduled);
    }

    @Property
    void payingLaterUnderFollowingNeverRaisesThePriceAtPositiveYields(@ForAll("scenarios") Scenario scenario) {
        Assume.that(scenario.yield().signum() > 0);

        PricingResult scheduled = simpleFinalPeriod.priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());
        PricingResult paid = actualPayment.priceFromYield(scenario.bond(), scenario.settlement(), scenario.yield());

        assertThat(paid.dirtyPrice()).isLessThanOrEqualTo(scheduled.dirtyPrice());
    }
}
