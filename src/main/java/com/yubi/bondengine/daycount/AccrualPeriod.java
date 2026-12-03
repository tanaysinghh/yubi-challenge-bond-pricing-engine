package com.yubi.bondengine.daycount;

import com.yubi.bondengine.time.CouponCycle;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

public record AccrualPeriod(LocalDate start, LocalDate end, CouponCycle cycle) {

    public AccrualPeriod {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Accrual end " + end + " is before start " + start);
        }
    }

    public static AccrualPeriod of(LocalDate start, LocalDate end) {
        return new AccrualPeriod(start, end, null);
    }

    public static AccrualPeriod of(LocalDate start, LocalDate end, CouponCycle cycle) {
        return new AccrualPeriod(start, end, Objects.requireNonNull(cycle, "cycle"));
    }

    public Optional<CouponCycle> couponCycle() {
        return Optional.ofNullable(cycle);
    }

    public long actualDays() {
        return ChronoUnit.DAYS.between(start, end);
    }

    public boolean isEmpty() {
        return start.equals(end);
    }

    public boolean endOfMonthApplies() {
        return cycle != null && cycle.endOfMonthApplies();
    }
}
