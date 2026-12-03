package com.yubi.bondengine.time;

import com.yubi.bondengine.numeric.Precision;

import java.math.BigDecimal;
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

    public BigDecimal couponPeriodsBetween(LocalDate start, LocalDate end) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("End " + end + " is before start " + start);
        }
        BigDecimal periods = BigDecimal.ZERO;
        int index = periodIndexOnOrBefore(start);
        LocalDate notionalStart = dateAt(index);
        while (notionalStart.isBefore(end)) {
            LocalDate notionalEnd = dateAt(index + 1);
            LocalDate overlapStart = notionalStart.isAfter(start) ? notionalStart : start;
            LocalDate overlapEnd = notionalEnd.isBefore(end) ? notionalEnd : end;
            periods = Precision.add(periods, Precision.ratio(
                    ChronoUnit.DAYS.between(overlapStart, overlapEnd),
                    ChronoUnit.DAYS.between(notionalStart, notionalEnd)));
            index++;
            notionalStart = notionalEnd;
        }
        return periods;
    }

    public boolean isRegularPeriod(LocalDate start, LocalDate end) {
        int index = periodIndexOnOrBefore(start);
        return dateAt(index).equals(start) && dateAt(index + 1).equals(end);
    }

    public static boolean isMonthEnd(LocalDate date) {
        return date.getDayOfMonth() == date.lengthOfMonth();
    }
}
