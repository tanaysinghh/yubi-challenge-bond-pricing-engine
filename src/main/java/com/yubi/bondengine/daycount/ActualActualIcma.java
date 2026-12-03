package com.yubi.bondengine.daycount;

import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.CouponCycle;

import java.math.BigDecimal;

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
        return Precision.divide(
                cycle.couponPeriodsBetween(period.start(), period.end()),
                BigDecimal.valueOf(cycle.frequency().paymentsPerYear()));
    }

    @Override
    public String toString() {
        return name();
    }
}
