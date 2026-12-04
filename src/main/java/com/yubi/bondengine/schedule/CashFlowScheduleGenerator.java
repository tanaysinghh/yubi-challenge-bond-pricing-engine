package com.yubi.bondengine.schedule;

import com.yubi.bondengine.daycount.AccrualPeriod;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CashFlowScheduleGenerator implements ScheduleProvider {

    @Override
    public List<CashFlow> scheduleFor(Bond bond) {
        return generate(bond);
    }

    public List<CashFlow> generate(Bond bond) {
        CouponCycle cycle = bond.couponCycle();
        List<LocalDate> boundaries = accrualBoundaries(bond, cycle);
        BigDecimal annualCoupon = Precision.multiply(bond.faceValue(), bond.couponRate());
        int lastPeriod = boundaries.size() - 1;
        LocalDate redemptionDate = bond.redemptionDate();

        List<CashFlow> cashFlows = new ArrayList<>(lastPeriod);
        for (int period = 1; period <= lastPeriod; period++) {
            LocalDate start = boundaries.get(period - 1);
            LocalDate end = boundaries.get(period);
            BigDecimal yearFraction = bond.dayCount().yearFraction(AccrualPeriod.of(start, end, cycle));
            LocalDate paymentDate = period == lastPeriod
                    ? redemptionDate
                    : earlier(bond.couponBusinessDayConvention().adjust(end, bond.calendar()), redemptionDate);
            cashFlows.add(new CashFlow(
                    period,
                    start,
                    end,
                    paymentDate,
                    yearFraction,
                    Precision.multiply(annualCoupon, yearFraction),
                    period == lastPeriod ? bond.faceValue() : BigDecimal.ZERO,
                    !cycle.isRegularPeriod(start, end)));
        }
        return List.copyOf(cashFlows);
    }

    public List<LocalDate> accrualBoundaries(Bond bond, CouponCycle cycle) {
        List<LocalDate> dates = bond.stubConvention().generatedBackwardFromMaturity()
                ? backwardFromMaturity(bond, cycle)
                : forwardFromIssue(bond, cycle);
        return bond.accrueToAdjustedMaturity() ? endOnRedemptionDate(dates, bond.redemptionDate()) : dates;
    }

    private static LocalDate earlier(LocalDate first, LocalDate second) {
        return first.isBefore(second) ? first : second;
    }

    private static List<LocalDate> endOnRedemptionDate(List<LocalDate> dates, LocalDate redemptionDate) {
        dates.removeLast();
        while (dates.size() > 1 && !dates.getLast().isBefore(redemptionDate)) {
            dates.removeLast();
        }
        dates.add(redemptionDate);
        return dates;
    }

    private static List<LocalDate> backwardFromMaturity(Bond bond, CouponCycle cycle) {
        LocalDate issue = bond.issueDate();
        List<LocalDate> dates = new ArrayList<>();
        int offset = 0;
        LocalDate date = cycle.dateAt(offset);
        while (date.isAfter(issue)) {
            dates.add(date);
            date = cycle.dateAt(--offset);
        }
        dates.add(issue);
        Collections.reverse(dates);
        boolean hasStub = !date.equals(issue);
        if (hasStub && bond.stubConvention().mergesStubIntoAdjacentPeriod() && dates.size() > 2) {
            dates.remove(1);
        }
        return dates;
    }

    private static List<LocalDate> forwardFromIssue(Bond bond, CouponCycle cycle) {
        LocalDate maturity = bond.maturityDate();
        List<LocalDate> dates = new ArrayList<>();
        int offset = 0;
        LocalDate date = cycle.dateAt(offset);
        while (date.isBefore(maturity)) {
            dates.add(date);
            date = cycle.dateAt(++offset);
        }
        dates.add(maturity);
        boolean hasStub = !date.equals(maturity);
        if (hasStub && bond.stubConvention().mergesStubIntoAdjacentPeriod() && dates.size() > 2) {
            dates.remove(dates.size() - 2);
        }
        return dates;
    }
}
