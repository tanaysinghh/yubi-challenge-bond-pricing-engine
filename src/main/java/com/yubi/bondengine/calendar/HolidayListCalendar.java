package com.yubi.bondengine.calendar;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.TreeSet;

public final class HolidayListCalendar implements HolidayCalendar {

    private final String name;
    private final NavigableSet<LocalDate> holidays;

    public HolidayListCalendar(String name, Collection<LocalDate> holidays) {
        this.name = Objects.requireNonNull(name, "name");
        this.holidays = Collections.unmodifiableNavigableSet(new TreeSet<>(Objects.requireNonNull(holidays, "holidays")));
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean isBusinessDay(LocalDate date) {
        return !WeekendCalendar.isWeekend(date) && !holidays.contains(date);
    }

    public NavigableSet<LocalDate> holidays() {
        return holidays;
    }

    @Override
    public String toString() {
        return name;
    }
}
