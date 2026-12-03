package com.yubi.bondengine.time;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public record CouponCycle(LocalDate anchor, Frequency frequency, boolean endOfMonth) {

    public CouponCycle {
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(frequency, "frequency");
    }

    public boolean endOfMonthApplies() {
        return endOfMonth && isMonthEnd(anchor);
    }

    public LocalDate dateAt(int periodOffset) {
        LocalDate rolled = anchor.plusMonths((long) periodOffset * frequency.monthsPerPeriod());
        return endOfMonthApplies() ? rolled.withDayOfMonth(rolled.lengthOfMonth()) : rolled;
    }

    public int periodIndexOnOrBefore(LocalDate date) {
        Objects.requireNonNull(date, "date");
        long monthsFromAnchor = ChronoUnit.MONTHS.between(anchor, date);
        int index = Math.toIntExact(Math.floorDiv(monthsFromAnchor, frequency.monthsPerPeriod()));
        while (dateAt(index).isAfter(date)) {
            index--;
        }
        while (!dateAt(index + 1).isAfter(date)) {
            index++;
        }
        return index;
    }

    public boolean isRegularPeriod(LocalDate start, LocalDate end) {
        int index = periodIndexOnOrBefore(start);
        return dateAt(index).equals(start) && dateAt(index + 1).equals(end);
    }

    public static boolean isMonthEnd(LocalDate date) {
        return date.getDayOfMonth() == date.lengthOfMonth();
    }
}
