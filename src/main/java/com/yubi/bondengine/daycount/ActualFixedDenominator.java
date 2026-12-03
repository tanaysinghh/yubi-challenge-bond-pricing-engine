package com.yubi.bondengine.daycount;

import com.yubi.bondengine.numeric.Precision;

import java.math.BigDecimal;

abstract class ActualFixedDenominator implements DayCountConvention {

    private final long daysPerYear;

    protected ActualFixedDenominator(long daysPerYear) {
        this.daysPerYear = daysPerYear;
    }

    @Override
    public final long dayCount(AccrualPeriod period) {
        return period.actualDays();
    }

    @Override
    public final BigDecimal yearFraction(AccrualPeriod period) {
        return Precision.ratio(period.actualDays(), daysPerYear);
    }

    @Override
    public String toString() {
        return name();
    }
}
