package com.yubi.bondengine.pricing;

import com.yubi.bondengine.daycount.AccrualPeriod;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.numeric.BigMath;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class DiscountSchedule implements PriceFunction {

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private final LocalDate settlementDate;
    private final List<CashFlow> cashFlows;
    private final List<BigDecimal> amounts;
    private final List<BigDecimal> periodsFromSettlement;
    private final List<BigDecimal> periodLengths;
    private final List<BigDecimal> paymentOffsets;
    private final BigDecimal accruedInterest;
    private final boolean exCoupon;
    private final BigDecimal paymentsPerYear;
    private final boolean simpleInterest;

    private DiscountSchedule(LocalDate settlementDate, List<CashFlow> cashFlows, List<BigDecimal> periodsFromSettlement,
                             List<BigDecimal> periodLengths, List<BigDecimal> paymentOffsets,
                             BigDecimal accruedInterest, boolean exCoupon, int paymentsPerYear,
                             boolean simpleInterest) {
        this.settlementDate = settlementDate;
        this.cashFlows = List.copyOf(cashFlows);
        this.amounts = cashFlows.stream().map(CashFlow::totalAmount).toList();
        this.periodsFromSettlement = List.copyOf(periodsFromSettlement);
        this.periodLengths = List.copyOf(periodLengths);
        this.paymentOffsets = List.copyOf(paymentOffsets);
        this.accruedInterest = accruedInterest;
        this.exCoupon = exCoupon;
        this.paymentsPerYear = BigDecimal.valueOf(paymentsPerYear);
        this.simpleInterest = simpleInterest;
    }

    public static DiscountSchedule of(Bond bond, List<CashFlow> schedule, LocalDate settlementDate,
                                      PricingConventions conventions) {
        Objects.requireNonNull(settlementDate, "settlementDate");
        if (settlementDate.isBefore(bond.issueDate())) {
            throw new IllegalArgumentException(
                    "Settlement " + settlementDate + " is before issue " + bond.issueDate());
        }
        int current = firstPeriodEndingAfter(schedule, settlementDate);
        LocalDate redemptionPayment = schedule.getLast().paymentDate();
        if (!redemptionPayment.isAfter(settlementDate)) {
            throw new IllegalArgumentException("Settlement " + settlementDate + " is on or after the redemption payment "
                    + redemptionPayment + "; every remaining cash flow belongs to the seller");
        }
        CashFlow period = schedule.get(current);
        CouponCycle cycle = bond.couponCycle();

        BigDecimal elapsedYearFraction = bond.dayCount().yearFraction(
                AccrualPeriod.of(period.accrualStartDate(), settlementDate, cycle));
        BigDecimal grossAccrued = Precision.multiply(
                Precision.multiply(bond.faceValue(), bond.couponRate()), elapsedYearFraction);
        boolean exCoupon = paidToSeller(period, settlementDate) || bond.hasExCouponPeriod()
                && !settlementDate.isBefore(bond.exCouponDate(period.accrualEndDate()));
        BigDecimal accrued = exCoupon ? Precision.subtract(grossAccrued, period.couponAmount()) : grossAccrued;

        BigDecimal time = periodsRemaining(bond, cycle, period, settlementDate, elapsedYearFraction);

        List<CashFlow> remaining = new ArrayList<>();
        List<BigDecimal> times = new ArrayList<>();
        List<BigDecimal> lengths = new ArrayList<>();
        remaining.add(exCoupon ? withoutCoupon(period) : period);
        times.add(time);
        lengths.add(time);
        for (CashFlow flow : schedule.subList(current + 1, schedule.size())) {
            BigDecimal length = couponPeriods(bond, cycle, flow.accrualStartDate(), flow.accrualEndDate());
            time = Precision.add(time, length);
            if (paidToSeller(flow, settlementDate)) {
                accrued = Precision.subtract(accrued, flow.couponAmount());
                remaining.add(withoutCoupon(flow));
            } else {
                remaining.add(flow);
            }
            times.add(time);
            lengths.add(length);
        }
        List<BigDecimal> offsets = conventions.discountDateMode() == DiscountDateMode.ACTUAL_PAYMENT
                ? shiftToPaymentDates(remaining, times, cycle, settlementDate)
                : Collections.nCopies(remaining.size(), BigDecimal.ZERO);
        boolean simple = conventions.simpleInterestInFinalPeriod() && remaining.size() == 1;
        return new DiscountSchedule(settlementDate, remaining, times, lengths, offsets, accrued, exCoupon,
                bond.frequency().paymentsPerYear(), simple);
    }

    private static List<BigDecimal> shiftToPaymentDates(List<CashFlow> flows, List<BigDecimal> times,
                                                        CouponCycle cycle, LocalDate settlementDate) {
        List<BigDecimal> offsets = new ArrayList<>(flows.size());
        for (int i = 0; i < flows.size(); i++) {
            CashFlow flow = flows.get(i);
            if (paidToSeller(flow, settlementDate)) {
                offsets.add(BigDecimal.ZERO);
                continue;
            }
            BigDecimal offset = signedPeriodsBetween(cycle, flow.accrualEndDate(), flow.paymentDate());
            offsets.add(offset);
            times.set(i, Precision.add(times.get(i), offset));
        }
        return offsets;
    }

    private static boolean paidToSeller(CashFlow flow, LocalDate settlementDate) {
        return !flow.paymentDate().isAfter(settlementDate);
    }

    private static BigDecimal signedPeriodsBetween(CouponCycle cycle, LocalDate from, LocalDate to) {
        return to.isBefore(from) ? cycle.couponPeriodsBetween(to, from).negate() : cycle.couponPeriodsBetween(from, to);
    }

    public LocalDate settlementDate() {
        return settlementDate;
    }

    public List<CashFlow> cashFlows() {
        return cashFlows;
    }

    public List<BigDecimal> periodsFromSettlement() {
        return periodsFromSettlement;
    }

    public BigDecimal accruedInterest() {
        return accruedInterest;
    }

    public boolean exCoupon() {
        return exCoupon;
    }

    public boolean simpleInterest() {
        return simpleInterest;
    }

    public BigDecimal yearsToFinalCashFlow() {
        return Precision.divide(periodsFromSettlement.getLast(), paymentsPerYear);
    }

    @Override
    public BigDecimal minimumYield() {
        BigDecimal periodsToBreak = simpleInterest ? periodsFromSettlement.getFirst() : BigDecimal.ONE;
        return Precision.divide(paymentsPerYear, periodsToBreak).negate();
    }

    @Override
    public PriceSensitivity evaluate(BigDecimal yield) {
        Objects.requireNonNull(yield, "yield");
        if (yield.compareTo(minimumYield()) <= 0) {
            throw new IllegalArgumentException(
                    "Yield " + yield + " must be greater than " + minimumYield() + " for this bond");
        }
        return simpleInterest ? evaluateSimpleInterest(yield) : evaluateCompounded(yield);
    }

    private PriceSensitivity evaluateSimpleInterest(BigDecimal yield) {
        BigDecimal tau = Precision.divide(periodsFromSettlement.getFirst(), paymentsPerYear);
        BigDecimal denominator = Precision.add(BigDecimal.ONE, Precision.multiply(yield, tau));
        BigDecimal price = Precision.divide(amounts.getFirst(), denominator);
        BigDecimal priceTimesTau = Precision.multiply(price, tau);
        BigDecimal first = Precision.divide(priceTimesTau, denominator).negate();
        BigDecimal second = Precision.divide(
                Precision.multiply(priceTimesTau, Precision.multiply(TWO, tau)),
                Precision.multiply(denominator, denominator));
        return new PriceSensitivity(price, first, second, priceTimesTau);
    }

    private PriceSensitivity evaluateCompounded(BigDecimal yield) {
        BigDecimal base = Precision.add(BigDecimal.ONE, Precision.divide(yield, paymentsPerYear));
        BigDecimal logBase = BigMath.ln(base);
        BigDecimal inverseBase = Precision.divide(BigDecimal.ONE, base);

        BigDecimal price = BigDecimal.ZERO;
        BigDecimal timeWeighted = BigDecimal.ZERO;
        BigDecimal curvatureWeighted = BigDecimal.ZERO;
        BigDecimal discountFactor = BigDecimal.ONE;
        for (int i = 0; i < amounts.size(); i++) {
            BigDecimal step = periodLengths.get(i);
            discountFactor = step.compareTo(BigDecimal.ONE) == 0
                    ? Precision.multiply(discountFactor, inverseBase)
                    : Precision.multiply(discountFactor, BigMath.exp(Precision.multiply(step, logBase).negate()));
            BigDecimal offset = paymentOffsets.get(i);
            BigDecimal paymentDiscountFactor = offset.signum() == 0
                    ? discountFactor
                    : Precision.multiply(discountFactor, BigMath.exp(Precision.multiply(offset, logBase).negate()));
            BigDecimal time = periodsFromSettlement.get(i);
            BigDecimal presentValue = Precision.multiply(amounts.get(i), paymentDiscountFactor);
            price = Precision.add(price, presentValue);
            timeWeighted = Precision.add(timeWeighted, Precision.multiply(presentValue, time));
            curvatureWeighted = Precision.add(curvatureWeighted,
                    Precision.multiply(presentValue, Precision.multiply(time, Precision.add(time, BigDecimal.ONE))));
        }
        BigDecimal first = Precision.divide(timeWeighted, Precision.multiply(paymentsPerYear, base)).negate();
        BigDecimal second = Precision.divide(curvatureWeighted,
                Precision.multiply(Precision.multiply(paymentsPerYear, paymentsPerYear), Precision.multiply(base, base)));
        return new PriceSensitivity(price, first, second, Precision.divide(timeWeighted, paymentsPerYear));
    }

    private static int firstPeriodEndingAfter(List<CashFlow> schedule, LocalDate settlementDate) {
        for (int i = 0; i < schedule.size(); i++) {
            if (schedule.get(i).accrualEndDate().isAfter(settlementDate)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Settlement " + settlementDate
                + " is on or after the final accrual date " + schedule.getLast().accrualEndDate()
                + "; the bond has no remaining cash flows");
    }

    private static BigDecimal periodsRemaining(Bond bond, CouponCycle cycle, CashFlow period, LocalDate settlementDate,
                                               BigDecimal elapsedYearFraction) {
        LocalDate start = period.accrualStartDate();
        LocalDate end = period.accrualEndDate();
        int index = cycle.periodIndexOnOrBefore(settlementDate);
        LocalDate notionalStart = cycle.dateAt(index);
        LocalDate notionalEnd = cycle.dateAt(index + 1);
        LocalDate pieceStart = notionalStart.isAfter(start) ? notionalStart : start;
        LocalDate pieceEnd = notionalEnd.isBefore(end) ? notionalEnd : end;
        if (pieceStart.equals(start) && pieceEnd.equals(end)) {
            BigDecimal remainingShare = BigDecimal.ONE.subtract(
                    elapsedShare(start, end, settlementDate, elapsedYearFraction, period.yearFraction()));
            return Precision.multiply(couponPeriods(bond, cycle, start, end), remainingShare);
        }
        BigDecimal pieceElapsed = bond.dayCount().yearFraction(AccrualPeriod.of(pieceStart, settlementDate, cycle));
        BigDecimal pieceLength = bond.dayCount().yearFraction(AccrualPeriod.of(pieceStart, pieceEnd, cycle));
        BigDecimal remainingShare = BigDecimal.ONE.subtract(
                elapsedShare(pieceStart, pieceEnd, settlementDate, pieceElapsed, pieceLength));
        return Precision.add(
                Precision.multiply(couponPeriods(bond, cycle, pieceStart, pieceEnd), remainingShare),
                couponPeriods(bond, cycle, pieceEnd, end));
    }

    private static BigDecimal couponPeriods(Bond bond, CouponCycle cycle, LocalDate start, LocalDate end) {
        if (bond.dayCount().measuresIrregularPeriodsInOwnDays() && !cycle.isRegularPeriod(start, end)) {
            BigDecimal ownDays = bond.dayCount().yearFraction(AccrualPeriod.of(start, end, cycle));
            if (ownDays.signum() > 0) {
                return Precision.multiply(ownDays, BigDecimal.valueOf(bond.frequency().paymentsPerYear()));
            }
        }
        return cycle.couponPeriodsBetween(start, end);
    }

    private static BigDecimal elapsedShare(LocalDate start, LocalDate end, LocalDate settlementDate,
                                           BigDecimal elapsedYearFraction, BigDecimal yearFraction) {
        if (yearFraction.signum() > 0) {
            BigDecimal share = Precision.divide(elapsedYearFraction, yearFraction);
            if (share.signum() >= 0 && share.compareTo(BigDecimal.ONE) < 0) {
                return share;
            }
        }
        return Precision.ratio(ChronoUnit.DAYS.between(start, settlementDate), ChronoUnit.DAYS.between(start, end));
    }

    private static CashFlow withoutCoupon(CashFlow flow) {
        return new CashFlow(flow.periodNumber(), flow.accrualStartDate(), flow.accrualEndDate(), flow.paymentDate(),
                flow.yearFraction(), BigDecimal.ZERO, flow.principalAmount(), flow.stub());
    }
}
