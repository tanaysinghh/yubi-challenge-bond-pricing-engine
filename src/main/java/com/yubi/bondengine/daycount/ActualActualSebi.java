package com.yubi.bondengine.daycount;

import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;
import com.yubi.bondengine.time.Frequency;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.temporal.ChronoUnit;

public final class ActualActualSebi implements DayCountConvention {

    private static final long LEAP_YEAR_BASIS = 366;
    private static final long COMMON_YEAR_BASIS = 365;

    @Override
    public String name() {
        return "ACT/ACT SEBI";
    }

    @Override
    public long dayCount(AccrualPeriod period) {
        return period.actualDays();
    }

    @Override
    public BigDecimal yearFraction(AccrualPeriod period) {
        if (period.isEmpty()) {
            return BigDecimal.ZERO;
        }
        CouponCycle years = period.couponCycle()
                .map(cycle -> new CouponCycle(cycle.anchor(), Frequency.ANNUAL, cycle.endOfMonth()))
                .orElseGet(() -> new CouponCycle(period.end(), Frequency.ANNUAL, false));

        BigDecimal fraction = BigDecimal.ZERO;
        int index = years.periodIndexOnOrBefore(period.start());
        LocalDate yearStart = years.dateAt(index);
        while (yearStart.isBefore(period.end())) {
            LocalDate yearEnd = years.dateAt(index + 1);
            LocalDate overlapStart = yearStart.isAfter(period.start()) ? yearStart : period.start();
            LocalDate overlapEnd = yearEnd.isBefore(period.end()) ? yearEnd : period.end();
            long basis = containsLeapDay(yearStart, yearEnd) ? LEAP_YEAR_BASIS : COMMON_YEAR_BASIS;
            fraction = Precision.add(fraction,
                    Precision.ratio(ChronoUnit.DAYS.between(overlapStart, overlapEnd), basis));
            index++;
            yearStart = yearEnd;
        }
        return fraction;
    }

    static boolean containsLeapDay(LocalDate exclusiveStart, LocalDate inclusiveEnd) {
        for (int year = exclusiveStart.getYear(); year <= inclusiveEnd.getYear(); year++) {
            if (Year.isLeap(year)) {
                LocalDate leapDay = LocalDate.of(year, Month.FEBRUARY, 29);
                if (leapDay.isAfter(exclusiveStart) && !leapDay.isAfter(inclusiveEnd)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return name();
    }
}
