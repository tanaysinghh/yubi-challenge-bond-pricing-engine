package com.yubi.bondengine.calendar;

import java.util.Locale;

public final class HolidayCalendars {

    public static final HolidayCalendar WEEKENDS = new WeekendCalendar();

    static final String NSE_RESOURCE = "calendars/nse.csv";

    private HolidayCalendars() {
    }

    public static HolidayCalendar nse() {
        return NseHolder.INSTANCE;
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
