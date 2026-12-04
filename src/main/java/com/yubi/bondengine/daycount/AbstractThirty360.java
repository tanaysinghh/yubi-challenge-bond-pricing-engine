package com.yubi.bondengine.daycount;

import com.yubi.bondengine.numeric.Precision;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;

abstract class AbstractThirty360 implements DayCountConvention {

    private static final long DAYS_PER_YEAR = 360;
    private static final long DAYS_PER_MONTH = 30;

    protected record AdjustedDays(int startDay, int endDay) {
    }

    protected abstract AdjustedDays adjustDays(AccrualPeriod period);

    @Override
    public final boolean measuresIrregularPeriodsInOwnDays() {
        return true;
    }

    @Override
    public final long dayCount(AccrualPeriod period) {
        LocalDate start = period.start();
        LocalDate end = period.end();
        AdjustedDays days = adjustDays(period);
        return DAYS_PER_YEAR * (end.getYear() - start.getYear())
                + DAYS_PER_MONTH * (end.getMonthValue() - start.getMonthValue())
                + (days.endDay() - days.startDay());
    }

    @Override
    public final BigDecimal yearFraction(AccrualPeriod period) {
        return Precision.ratio(dayCount(period), DAYS_PER_YEAR);
    }

    @Override
    public String toString() {
        return name();
    }

    protected static boolean isLastDayOfFebruary(LocalDate date) {
        return date.getMonth() == Month.FEBRUARY && date.getDayOfMonth() == date.lengthOfMonth();
    }
}
