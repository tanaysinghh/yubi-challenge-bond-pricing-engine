package com.yubi.bondengine.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;

public final class WeekendCalendar implements HolidayCalendar {

    @Override
    public String name() {
        return "WEEKENDS";
    }

    @Override
    public boolean isBusinessDay(LocalDate date) {
        return !isWeekend(date);
    }

    static boolean isWeekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }

    @Override
    public String toString() {
        return name();
    }
}
