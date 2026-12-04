package com.yubi.bondengine.calendar;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

public final class HolidayCalendars {

    public static final HolidayCalendar WEEKENDS = new WeekendCalendar();

    static final String NSE_RESOURCE = "calendars/nse.csv";

    private static final Map<String, List<String>> ALIASES = Map.of(
            "WEEKENDS", List.of("WEEKENDS", "WEEKEND", "NONE"),
            "NSE", List.of("NSE", "INDIA", "IN"));

    private HolidayCalendars() {
    }

    public static HolidayCalendar nse() {
        return NseHolder.INSTANCE;
    }

    public static List<HolidayCalendar> all() {
        return List.of(WEEKENDS, nse());
    }

    public static List<String> aliases(HolidayCalendar calendar) {
        return ALIASES.getOrDefault(calendar.name(), List.of(calendar.name()));
    }

    public static SortedSet<Integer> holidayYears(HolidayCalendar calendar) {
        SortedSet<Integer> years = new TreeSet<>();
        if (calendar instanceof HolidayListCalendar list) {
            list.holidays().forEach(date -> years.add(date.getYear()));
        }
        return years;
    }

    public static HolidayCalendar byName(String name) {
        if (name == null) {
            throw new IllegalArgumentException("Calendar name is required");
        }
        return switch (name.strip().toUpperCase(Locale.ROOT)) {
            case "WEEKENDS", "WEEKEND", "NONE" -> WEEKENDS;
            case "NSE", "INDIA", "IN" -> nse();
            default -> throw new IllegalArgumentException("Unknown holiday calendar: " + name
                    + ". Supported: WEEKENDS, NSE");
        };
    }

    private static final class NseHolder {
        private static final HolidayCalendar INSTANCE =
                new HolidayListCalendar("NSE", HolidayFileLoader.loadResource(NSE_RESOURCE));
    }
}
