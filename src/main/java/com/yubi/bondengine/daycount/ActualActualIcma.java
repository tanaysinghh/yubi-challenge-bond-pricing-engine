package com.yubi.bondengine.daycount;

import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public final class ActualActualIcma implements DayCountConvention {

    @Override
    public String name() {
        return "ACT/ACT ICMA";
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
        CouponCycle cycle = period.couponCycle().orElseThrow(() -> new IllegalArgumentException(
                "ACT/ACT ICMA requires the coupon cycle that defines the reference periods"));
        long paymentsPerYear = cycle.frequency().paymentsPerYear();

        BigDecimal fraction = BigDecimal.ZERO;
        int index = cycle.periodIndexOnOrBefore(period.start());
        LocalDate notionalStart = cycle.dateAt(index);
        while (notionalStart.isBefore(period.end())) {
            LocalDate notionalEnd = cycle.dateAt(index + 1);
            LocalDate overlapStart = later(notionalStart, period.start());
            LocalDate overlapEnd = earlier(notionalEnd, period.end());
            long overlapDays = ChronoUnit.DAYS.between(overlapStart, overlapEnd);
            long notionalDays = ChronoUnit.DAYS.between(notionalStart, notionalEnd);
            fraction = Precision.add(fraction, Precision.ratio(overlapDays, paymentsPerYear * notionalDays));
            index++;
            notionalStart = notionalEnd;
        }
        return fraction;
    }

    @Override
    public String toString() {
        return name();
    }

    private static LocalDate later(LocalDate first, LocalDate second) {
        return first.isAfter(second) ? first : second;
    }

    private static LocalDate earlier(LocalDate first, LocalDate second) {
        return first.isBefore(second) ? first : second;
    }
}
