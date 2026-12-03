package com.yubi.bondengine.calendar;

import java.time.LocalDate;
import java.util.Objects;

public interface HolidayCalendar {

    int MAX_CONSECUTIVE_NON_BUSINESS_DAYS = 366;

    String name();

    boolean isBusinessDay(LocalDate date);

    default boolean isHoliday(LocalDate date) {
        return !isBusinessDay(date);
    }

    default LocalDate rollForward(LocalDate date) {
        return roll(date, 1);
    }

    default LocalDate rollBackward(LocalDate date) {
        return roll(date, -1);
    }

    default LocalDate addBusinessDays(LocalDate date, int businessDays) {
        Objects.requireNonNull(date, "date");
        if (businessDays == 0) {
            return rollForward(date);
        }
        int step = Integer.signum(businessDays);
        LocalDate current = date;
        for (int remaining = Math.abs(businessDays); remaining > 0; remaining--) {
            current = roll(current.plusDays(step), step);
        }
        return current;
    }

    private LocalDate roll(LocalDate date, int step) {
        Objects.requireNonNull(date, "date");
        LocalDate current = date;
        for (int examined = 0; examined <= MAX_CONSECUTIVE_NON_BUSINESS_DAYS; examined++) {
            if (isBusinessDay(current)) {
                return current;
            }
            current = current.plusDays(step);
        }
        throw new IllegalStateException("Calendar " + name() + " has no business day within "
                + MAX_CONSECUTIVE_NON_BUSINESS_DAYS + " days of " + date);
    }
}
