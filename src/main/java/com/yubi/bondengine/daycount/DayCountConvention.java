package com.yubi.bondengine.daycount;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface DayCountConvention {

    String name();

    long dayCount(AccrualPeriod period);

    BigDecimal yearFraction(AccrualPeriod period);

    default boolean measuresIrregularPeriodsInOwnDays() {
        return false;
    }

    default long dayCount(LocalDate start, LocalDate end) {
        return dayCount(AccrualPeriod.of(start, end));
    }

    default BigDecimal yearFraction(LocalDate start, LocalDate end) {
        return yearFraction(AccrualPeriod.of(start, end));
    }
}
