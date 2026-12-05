package com.yubi.bondengine.pricing;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.domain.IndianCorporateBond;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.numeric.BigMath;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class BondPricerTest {

    private static final BigDecimal TIGHT = new BigDecimal("1e-25");

    private final BondPricer pricer = new BondPricer();

    private static Bond.Builder fivePercentSemiAnnual() {
        return Bond.builder()
                .faceValue("1000")
                .couponRate("0.05")
                .frequency(Frequency.SEMI_ANNUAL)
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2029, 1, 15));
    }

    private static BigDecimal sumOfCashFlows(List<CashFlow> flows) {
        return flows.stream().map(CashFlow::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void settlementOnCouponDateHasZeroAccruedAndExcludesThatCoupon() {
        PricingResult result = pricer.priceFromYield(fivePercentSemiAnnual().build(),
                LocalDate.of(2025, 1, 15), new BigDecimal("0.06"));

        assertThat(result.accruedInterest()).isEqualByComparingTo("0");
        assertThat(result.cleanPrice()).isEqualByComparingTo(result.dirtyPrice());
        assertThat(result.cashFlows()).hasSize(8);
        assertThat(result.cashFlows().getFirst().accrualEndDate()).isEqualTo(LocalDate.of(2025, 7, 15));
    }

    @Test
    void settlementOneDayBeforeMaturityUsesSimpleInterest() {
        Bond bond = fivePercentSemiAnnual().build();
        BigDecimal yield = new BigDecimal("0.06");

        PricingResult result = pricer.priceFromYield(bond, LocalDate.of(2029, 1, 14), yield);

        BigDecimal tau = Precision.ratio(1, 184 * 2);
        BigDecimal expectedDirty = Precision.divide(new BigDecimal("1025"),
                BigDecimal.ONE.add(yield.multiply(tau)));
        assertThat(result.dirtyPrice()).isCloseTo(expectedDirty, within(TIGHT));
        assertThat(result.accruedInterest()).isCloseTo(
                new BigDecimal("25").multiply(Precision.ratio(183, 184)), within(TIGHT));
        assertThat(result.macaulayDuration()).isCloseTo(tau, within(TIGHT));
    }

    @Test
    void finalPeriodCanBeCompoundedInsteadOfSimple() {
        BondPricer compounding = new BondPricer(PricingConventions.DEFAULT.withSimpleInterestInFinalPeriod(false));

        PricingResult result = compounding.priceFromYield(fivePercentSemiAnnual().build(),
                LocalDate.of(2029, 1, 14), new BigDecimal("0.06"));

        BigDecimal expected = new BigDecimal("1025").multiply(
                BigMath.pow(new BigDecimal("1.03"), Precision.ratio(-1, 184)));
        assertThat(result.dirtyPrice()).isCloseTo(expected, within(new BigDecimal("1e-28")));
    }

    @Test
    void exCouponSettlementDropsTheCouponAndMakesAccruedNegative() {
        BigDecimal yield = new BigDecimal("0.06");
        LocalDate settlement = LocalDate.of(2025, 7, 10);
        PricingResult cum = pricer.priceFromYield(fivePercentSemiAnnual().build(), settlement, yield);
        PricingResult ex = pricer.priceFromYield(
                fivePercentSemiAnnual().exCouponBusinessDays(5).build(), settlement, yield);

        BigDecimal coupon = new BigDecimal("25");
        BigDecimal discountedCoupon = coupon.multiply(
                BigMath.pow(new BigDecimal("1.03"), Precision.ratio(5, 181).negate()));
        assertThat(ex.exCoupon()).isTrue();
        assertThat(cum.exCoupon()).isFalse();
        assertThat(ex.accruedInterest()).isNegative();
        assertThat(ex.accruedInterest()).isCloseTo(cum.accruedInterest().subtract(coupon), within(TIGHT));
        assertThat(ex.accruedInterest()).isCloseTo(coupon.multiply(Precision.ratio(-5, 181)), within(TIGHT));
        assertThat(ex.dirtyPrice()).isCloseTo(cum.dirtyPrice().subtract(discountedCoupon), within(TIGHT));
        assertThat(ex.cleanPrice().subtract(cum.cleanPrice()))
                .isCloseTo(coupon.subtract(discountedCoupon), within(TIGHT));
        assertThat(ex.cashFlows().getFirst().couponAmount()).isZero();
    }

    @Test
    void settlementBeforeTheExCouponDateIsCumCoupon() {
        PricingResult result = pricer.priceFromYield(fivePercentSemiAnnual().exCouponBusinessDays(5).build(),
                LocalDate.of(2025, 7, 7), new BigDecimal("0.06"));

        assertThat(result.exCoupon()).isFalse();
        assertThat(result.accruedInterest()).isPositive();
    }

    @Test
    void discountDateModesAgreeWhenNoPaymentDateIsAdjusted() {
        BondPricer actual = new BondPricer(PricingConventions.DEFAULT.withDiscountDateMode(DiscountDateMode.ACTUAL_PAYMENT));
        Bond bond = fivePercentSemiAnnual().maturityDate(LocalDate.of(2026, 1, 15)).build();
        LocalDate settlement = LocalDate.of(2025, 3, 1);

        PricingResult scheduled = pricer.priceFromYield(bond, settlement, new BigDecimal("0.06"));
        PricingResult paid = actual.priceFromYield(bond, settlement, new BigDecimal("0.06"));

        assertThat(scheduled.cashFlows()).allSatisfy(flow -> assertThat(flow.paymentDate()).isEqualTo(flow.accrualEndDate()));

        assertThat(paid.dirtyPrice()).isCloseTo(scheduled.dirtyPrice(), within(TIGHT));
    }

    @Test
    void actualPaymentModeDiscountsAWeekendCouponToTheDayItIsPaid() {
        Bond bond = Bond.builder()
                .faceValue("1000")
                .couponRate("0.08")
                .frequency(Frequency.ANNUAL)
                .issueDate(LocalDate.of(2025, 3, 15))
                .maturityDate(LocalDate.of(2027, 3, 15))
                .build();
        LocalDate settlement = LocalDate.of(2025, 3, 15);
        BigDecimal yield = new BigDecimal("0.07");
        BigDecimal base = new BigDecimal("1.07");
        BondPricer actual = new BondPricer(PricingConventions.DEFAULT.withDiscountDateMode(DiscountDateMode.ACTUAL_PAYMENT));

        PricingResult scheduled = pricer.priceFromYield(bond, settlement, yield);
        PricingResult paid = actual.priceFromYield(bond, settlement, yield);

        assertThat(scheduled.cashFlows().getFirst().paymentDate()).isEqualTo(LocalDate.of(2026, 3, 16));
        BigDecimal expectedScheduled = Precision.add(
                Precision.divide(new BigDecimal("80"), base),
                Precision.divide(new BigDecimal("1080"), base.pow(2)));
        BigDecimal expectedActual = Precision.add(
                Precision.multiply(new BigDecimal("80"),
                        BigMath.pow(base, Precision.add(BigDecimal.ONE, Precision.ratio(1, 365)).negate())),
                Precision.divide(new BigDecimal("1080"), base.pow(2)));
        assertThat(scheduled.dirtyPrice()).isCloseTo(expectedScheduled, within(TIGHT));
        assertThat(paid.dirtyPrice()).isCloseTo(expectedActual, within(TIGHT));
        assertThat(paid.dirtyPrice()).isLessThan(scheduled.dirtyPrice());
        assertThat(actual.priceFromCleanPrice(bond, settlement, paid.cleanPrice(), PriceBasis.AMOUNT).yieldToMaturity())
                .isCloseTo(yield, within(new BigDecimal("1e-18")));
    }

    private static final BondPricer ACTUAL =
            new BondPricer(PricingConventions.DEFAULT.withDiscountDateMode(DiscountDateMode.ACTUAL_PAYMENT));

    private static Bond.Builder annualEightPercentPaidPreceding() {
        return Bond.builder()
                .faceValue("1000")
                .couponRate("0.08")
                .frequency(Frequency.ANNUAL)
                .issueDate(LocalDate.of(2024, 5, 9))
                .maturityDate(LocalDate.of(2028, 5, 9))
                .couponBusinessDayConvention(BusinessDayConvention.PRECEDING);
    }

    @Test
    void couponRolledBackOntoSettlementBelongsToTheSellerExactlyLikeAnExCouponTrade() {
        LocalDate fridaySettlement = LocalDate.of(2026, 5, 8);
        BigDecimal yield = new BigDecimal("0.07");
        Bond paidOnSettlement = annualEightPercentPaidPreceding().build();
        Bond exCoupon = annualEightPercentPaidPreceding()
                .couponBusinessDayConvention(BusinessDayConvention.UNADJUSTED)
                .exCouponBusinessDays(1)
                .build();

        PricingResult rolled = pricer.priceFromYield(paidOnSettlement, fridaySettlement, yield);
        PricingResult ex = pricer.priceFromYield(exCoupon, fridaySettlement, yield);

        assertThat(rolled.cashFlows().getFirst().paymentDate()).isEqualTo(fridaySettlement);
        assertThat(rolled.cashFlows().getFirst().couponAmount()).isZero();
        assertThat(rolled.exCoupon()).isTrue();
        assertThat(rolled.accruedInterest()).isNegative();
        assertThat(rolled.accruedInterest()).isEqualByComparingTo(ex.accruedInterest());
        assertThat(rolled.dirtyPrice()).isEqualByComparingTo(ex.dirtyPrice());
        assertThat(rolled.cleanPrice()).isEqualByComparingTo(ex.cleanPrice());
        assertThat(rolled.modifiedDuration()).isEqualByComparingTo(ex.modifiedDuration());
    }

    @Test
    void couponRolledBackOntoSettlementPricesInActualPaymentMode() {
        LocalDate fridaySettlement = LocalDate.of(2026, 5, 8);
        BigDecimal yield = new BigDecimal("0.07");
        Bond bond = annualEightPercentPaidPreceding().build();

        PricingResult scheduled = pricer.priceFromYield(bond, fridaySettlement, yield);
        PricingResult paid = ACTUAL.priceFromYield(bond, fridaySettlement, yield);

        assertThat(paid.accruedInterest()).isEqualByComparingTo(scheduled.accruedInterest());
        assertThat(paid.cashFlows().getFirst().totalAmount()).isZero();
        assertThat(paid.dirtyPrice()).isPositive();
        assertThat(ACTUAL.priceFromCleanPrice(bond, fridaySettlement, paid.cleanPrice(), PriceBasis.AMOUNT)
                .yieldToMaturity()).isCloseTo(yield, within(new BigDecimal("1e-18")));
    }

    @Test
    void couponPaidBeforeASettlementInsideItsPeriodBelongsToTheSeller() {
        LocalDate saturdaySettlement = LocalDate.of(2027, 5, 8);
        Bond bond = annualEightPercentPaidPreceding().build();

        for (BondPricer each : List.of(pricer, ACTUAL)) {
            PricingResult result = each.priceFromYield(bond, saturdaySettlement, new BigDecimal("0.07"));

            assertThat(result.cashFlows().getFirst().paymentDate()).isEqualTo(LocalDate.of(2027, 5, 7));
            assertThat(result.cashFlows().getFirst().couponAmount()).isZero();
            assertThat(result.exCoupon()).isTrue();
            assertThat(result.accruedInterest()).isNegative();
            assertThat(result.cashFlows()).hasSize(2);
        }
    }

    @Test
    void couponPaidTheDayAfterSettlementStillBelongsToTheBuyer() {
        LocalDate thursdaySettlement = LocalDate.of(2026, 5, 7);

        for (BondPricer each : List.of(pricer, ACTUAL)) {
            PricingResult result = each.priceFromYield(
                    annualEightPercentPaidPreceding().build(), thursdaySettlement, new BigDecimal("0.07"));

            assertThat(result.exCoupon()).isFalse();
            assertThat(result.accruedInterest()).isPositive();
            assertThat(result.cashFlows().getFirst().couponAmount()).isEqualByComparingTo("80");
        }
    }

    @Test
    void couponInsideTheExCouponWindowAndPaidOnSettlementIsRemovedOnlyOnce() {
        LocalDate fridaySettlement = LocalDate.of(2026, 5, 8);
        BigDecimal yield = new BigDecimal("0.07");

        PricingResult both = pricer.priceFromYield(
                annualEightPercentPaidPreceding().exCouponBusinessDays(5).build(), fridaySettlement, yield);
        PricingResult paidOnly = pricer.priceFromYield(annualEightPercentPaidPreceding().build(), fridaySettlement, yield);

        assertThat(both.accruedInterest()).isEqualByComparingTo(paidOnly.accruedInterest());
        assertThat(both.dirtyPrice()).isEqualByComparingTo(paidOnly.dirtyPrice());
        assertThat(both.accruedInterest()).isGreaterThan(new BigDecimal("-80"));
    }

    @Test
    void settlementAfterTheRedemptionPaymentLeavesNothingToPriceInEitherMode() {
        Bond bond = Bond.builder()
                .faceValue("1000")
                .couponRate("0.08")
                .frequency(Frequency.ANNUAL)
                .issueDate(LocalDate.of(2024, 9, 15))
                .maturityDate(LocalDate.of(2025, 9, 14))
                .maturityBusinessDayConvention(BusinessDayConvention.PRECEDING)
                .build();

        for (BondPricer each : List.of(pricer, ACTUAL)) {
            assertThatThrownBy(() -> each.priceFromYield(bond, LocalDate.of(2025, 9, 13), new BigDecimal("0.07")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("on or after the redemption payment 2025-09-12");
        }
    }

    @Test
    void quotesPer100OfFaceAlongsideAmounts() {
        Bond bond = IndianCorporateBond.of(new BigDecimal("1000000"), new BigDecimal("0.0895"),
                LocalDate.of(2013, 11, 13), LocalDate.of(2018, 11, 13));

        PricingResult result = pricer.priceFromYield(bond, LocalDate.of(2016, 1, 15), new BigDecimal("0.09"));

        BigDecimal toPer100 = new BigDecimal("0.0001");
        assertThat(result.cleanPricePer100()).isCloseTo(result.cleanPrice().multiply(toPer100), within(TIGHT));
        assertThat(result.dirtyPricePer100()).isCloseTo(result.dirtyPrice().multiply(toPer100), within(TIGHT));
        assertThat(result.accruedPer100()).isCloseTo(result.accruedInterest().multiply(toPer100), within(TIGHT));
        assertThat(result.dv01Per100()).isCloseTo(result.dv01().multiply(toPer100), within(TIGHT));
        assertThat(result.cleanPricePer100()).isBetween(new BigDecimal("99"), new BigDecimal("101"));
    }

    @Test
    void yieldFromPricePer100MatchesYieldFromAmount() {
        Bond bond = IndianCorporateBond.of(new BigDecimal("1000000"), new BigDecimal("0.0895"),
                LocalDate.of(2013, 11, 13), LocalDate.of(2018, 11, 13));
        LocalDate settlement = LocalDate.of(2016, 1, 15);

        PricingResult fromPer100 = pricer.priceFromCleanPrice(bond, settlement, new BigDecimal("99.25"));
        PricingResult fromAmount = pricer.priceFromCleanPrice(bond, settlement, new BigDecimal("992500"),
                PriceBasis.AMOUNT);

        assertThat(fromPer100.yieldToMaturity()).isEqualByComparingTo(fromAmount.yieldToMaturity());
        assertThat(fromPer100.cleanPricePer100()).isCloseTo(new BigDecimal("99.25"), within(new BigDecimal("1e-25")));
        assertThat(fromPer100.cleanPrice()).isCloseTo(new BigDecimal("992500"), within(new BigDecimal("1e-21")));
    }

    @Test
    void indianPresetIsExCouponFromTheDayAfterTheRecordDate() {
        Bond bond = IndianCorporateBond.of(new BigDecimal("1000000"), new BigDecimal("0.09"),
                LocalDate.of(2024, 9, 10), LocalDate.of(2029, 9, 10));
        BigDecimal yield = new BigDecimal("0.09");

        PricingResult onRecordDate = pricer.priceFromYield(bond, LocalDate.of(2025, 8, 26), yield);
        PricingResult dayAfter = pricer.priceFromYield(bond, LocalDate.of(2025, 8, 27), yield);

        assertThat(onRecordDate.exCoupon()).isFalse();
        assertThat(onRecordDate.accruedInterest()).isPositive();
        assertThat(dayAfter.exCoupon()).isTrue();
        assertThat(dayAfter.accruedInterest()).isCloseTo(
                new BigDecimal("90000").multiply(Precision.ratio(-14, 365)), within(TIGHT));
        assertThat(dayAfter.cashFlows().getFirst().couponAmount()).isZero();
    }

    @Test
    void zeroCouponBondHasNoAccruedAndDiscountsPrincipalOnly() {
        Bond bond = fivePercentSemiAnnual().couponRate("0").build();

        PricingResult result = pricer.priceFromYield(bond, LocalDate.of(2025, 3, 1), new BigDecimal("0.05"));

        BigDecimal periods = Precision.ratio(136, 181).add(BigDecimal.valueOf(7));
        BigDecimal expected = new BigDecimal("1000").multiply(BigMath.pow(new BigDecimal("1.025"), periods.negate()));
        assertThat(result.accruedInterest()).isEqualByComparingTo("0");
        assertThat(result.dirtyPrice()).isCloseTo(expected, within(new BigDecimal("1e-28")));
        assertThat(result.macaulayDuration()).isCloseTo(Precision.divide(periods, BigDecimal.valueOf(2)), within(TIGHT));
    }

    @Test
    void negativeYieldPricesAboveTheUndiscountedCashFlows() {
        Bond bond = fivePercentSemiAnnual().couponRate("0.001").build();
        LocalDate settlement = LocalDate.of(2024, 1, 15);

        PricingResult result = pricer.priceFromYield(bond, settlement, new BigDecimal("-0.01"));
        PricingResult solved = pricer.priceFromCleanPrice(bond, settlement, result.cleanPrice(), PriceBasis.AMOUNT);

        assertThat(result.dirtyPrice()).isGreaterThan(sumOfCashFlows(result.cashFlows()));
        assertThat(solved.yieldToMaturity()).isCloseTo(new BigDecimal("-0.01"), within(new BigDecimal("1e-18")));
    }

    @Test
    void zeroYieldPriceIsExactlyTheSumOfCashFlows() {
        PricingResult result = pricer.priceFromYield(fivePercentSemiAnnual().build(),
                LocalDate.of(2025, 3, 1), BigDecimal.ZERO);

        assertThat(result.dirtyPrice()).isEqualByComparingTo(sumOfCashFlows(result.cashFlows()));
    }

    @Test
    void yieldNearZeroIsSolvedAccurately() {
        Bond bond = fivePercentSemiAnnual().build();
        LocalDate settlement = LocalDate.of(2025, 3, 1);
        BigDecimal tiny = new BigDecimal("1e-12");

        PricingResult priced = pricer.priceFromYield(bond, settlement, tiny);
        PricingResult solved = pricer.priceFromCleanPrice(bond, settlement, priced.cleanPrice(), PriceBasis.AMOUNT);

        assertThat(priced.dirtyPrice()).isLessThan(sumOfCashFlows(priced.cashFlows()));
        assertThat(solved.yieldToMaturity()).isCloseTo(tiny, within(new BigDecimal("1e-19")));
    }

    @Test
    void fiftyYearBondPricesAtParAndRoundTrips() {
        Bond bond = Bond.builder()
                .faceValue("1000")
                .couponRate("0.04")
                .issueDate(LocalDate.of(2025, 6, 30))
                .maturityDate(LocalDate.of(2075, 6, 30))
                .endOfMonth(true)
                .build();
        LocalDate settlement = LocalDate.of(2025, 6, 30);

        PricingResult par = pricer.priceFromYield(bond, settlement, new BigDecimal("0.04"));
        PricingResult solved = pricer.priceFromCleanPrice(bond, settlement, new BigDecimal("850"), PriceBasis.AMOUNT);
        PricingResult repriced = pricer.priceFromYield(bond, settlement, solved.yieldToMaturity());

        assertThat(par.dirtyPrice()).isCloseTo(new BigDecimal("1000"), within(new BigDecimal("1e-26")));
        assertThat(par.cashFlows()).hasSize(100);
        assertThat(par.macaulayDuration()).isBetween(new BigDecimal("20"), new BigDecimal("50"));
        assertThat(repriced.cleanPrice()).isCloseTo(new BigDecimal("850"), within(new BigDecimal("1e-15")));
    }

    @Test
    void veryHighYieldIsPricedAndSolved() {
        Bond bond = fivePercentSemiAnnual().build();
        LocalDate settlement = LocalDate.of(2025, 3, 1);

        PricingResult priced = pricer.priceFromYield(bond, settlement, new BigDecimal("0.5"));
        PricingResult solved = pricer.priceFromCleanPrice(bond, settlement, priced.cleanPrice(), PriceBasis.AMOUNT);

        assertThat(priced.dirtyPrice()).isBetween(new BigDecimal("100"), new BigDecimal("500"));
        assertThat(solved.yieldToMaturity()).isCloseTo(new BigDecimal("0.5"), within(new BigDecimal("1e-18")));
    }

    @Test
    void riskMetricsAreConsistent() {
        BigDecimal yield = new BigDecimal("0.07");
        PricingResult result = pricer.priceFromYield(fivePercentSemiAnnual().build(), LocalDate.of(2025, 3, 1), yield);

        assertThat(result.macaulayDuration()).isCloseTo(
                result.modifiedDuration().multiply(new BigDecimal("1.035")), within(TIGHT));
        assertThat(result.dv01()).isCloseTo(
                result.modifiedDuration().multiply(result.dirtyPrice()).multiply(Precision.ONE_BASIS_POINT),
                within(TIGHT));
        assertThat(result.effectiveDuration()).isCloseTo(result.modifiedDuration(), within(new BigDecimal("1e-6")));
        assertThat(result.effectiveConvexity()).isCloseTo(result.convexity(), within(new BigDecimal("1e-4")));
        assertThat(result.convexity()).isPositive();
        assertThat(result.solverIterations()).isZero();
    }

    @Test
    void cleanPlusAccruedIsExactlyDirty() {
        PricingResult result = pricer.priceFromYield(fivePercentSemiAnnual().build(),
                LocalDate.of(2025, 3, 1), new BigDecimal("0.0612345"));

        assertThat(result.cleanPrice().add(result.accruedInterest())).isEqualByComparingTo(result.dirtyPrice());
    }

    @Test
    void sebiBondAccruesOnA366DayBasisInsideTheLeapYear() {
        Bond bond = IndianCorporateBond.of(new BigDecimal("1000000"), new BigDecimal("0.0895"),
                LocalDate.of(2013, 11, 13), LocalDate.of(2018, 11, 13));

        BigDecimal accrued = pricer.accruedInterest(bond, LocalDate.of(2016, 3, 1));

        assertThat(accrued).isCloseTo(new BigDecimal("89500").multiply(Precision.ratio(109, 366)), within(TIGHT));
    }

    @Test
    void rejectsSettlementOutsideTheBondLife() {
        Bond bond = fivePercentSemiAnnual().build();

        assertThatThrownBy(() -> pricer.priceFromYield(bond, LocalDate.of(2024, 1, 14), new BigDecimal("0.05")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("before issue");
        assertThatThrownBy(() -> pricer.priceFromYield(bond, LocalDate.of(2029, 1, 15), new BigDecimal("0.05")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no remaining cash flows");
    }

    @Test
    void nonPositiveDirtyTargetHasNoYieldEvenWhenItCancelsTheFaceValue() {
        Bond bond = fivePercentSemiAnnual().build();
        LocalDate onIssue = LocalDate.of(2024, 1, 15);

        for (String cleanAmount : List.of("-1000", "-500", "0")) {
            assertThatThrownBy(() -> pricer.priceFromCleanPrice(bond, onIssue, new BigDecimal(cleanAmount),
                    PriceBasis.AMOUNT))
                    .isInstanceOf(YieldNotFoundException.class)
                    .hasMessageContaining("non-positive");
        }
    }

    @Test
    void rejectsYieldOutsideTheDiscountingDomain() {
        assertThatThrownBy(() -> pricer.priceFromYield(fivePercentSemiAnnual().build(),
                LocalDate.of(2025, 3, 1), new BigDecimal("-2")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be greater than");
    }

    @Test
    void pricerIsSafeToShareAcrossThreads() {
        Bond bond = fivePercentSemiAnnual().build();
        List<BigDecimal> yields = IntStream.range(0, 200)
                .mapToObj(i -> new BigDecimal("0.01").add(new BigDecimal(i).movePointLeft(4)))
                .toList();

        List<BigDecimal> sequential = yields.stream()
                .map(y -> pricer.priceFromYield(bond, LocalDate.of(2025, 3, 1), y).cleanPrice()).toList();
        List<BigDecimal> parallel = yields.parallelStream()
                .map(y -> pricer.priceFromYield(bond, LocalDate.of(2025, 3, 1), y).cleanPrice()).toList();

        assertThat(parallel).isEqualTo(sequential);
    }
}
