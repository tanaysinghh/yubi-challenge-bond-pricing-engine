package com.yubi.bondengine.api;

import com.yubi.bondengine.calendar.HolidayCalendar;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConvention;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.time.Frequency;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class ConventionParser {

    private ConventionParser() {
    }

    public static <E extends Enum<E>> E parseEnum(Class<E> type, String field, String value) {
        String normalized = value.strip().toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_");
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(normalized)) {
                return constant;
            }
        }
        throw new UnknownConventionException(field, value, names(type));
    }

    public static Frequency parseFrequency(String field, String value) {
        String trimmed = value.strip();
        if (trimmed.chars().allMatch(Character::isDigit) && !trimmed.isEmpty() && trimmed.length() <= 2) {
            int payments = Integer.parseInt(trimmed);
            for (Frequency frequency : Frequency.values()) {
                if (frequency.paymentsPerYear() == payments) {
                    return frequency;
                }
            }
            throw new UnknownConventionException(field, value, frequencyNames());
        }
        try {
            return parseEnum(Frequency.class, field, trimmed);
        } catch (UnknownConventionException unknown) {
            throw new UnknownConventionException(field, value, frequencyNames());
        }
    }

    public static DayCountConvention parseDayCount(String field, String value) {
        try {
            return DayCountConventions.byName(value);
        } catch (IllegalArgumentException unknown) {
            throw new UnknownConventionException(field, value,
                    DayCountConventions.all().stream().map(DayCountConvention::name).toList());
        }
    }

    public static HolidayCalendar parseCalendar(String field, String value) {
        try {
            return HolidayCalendars.byName(value);
        } catch (IllegalArgumentException unknown) {
            throw new UnknownConventionException(field, value,
                    HolidayCalendars.all().stream().map(HolidayCalendar::name).toList());
        }
    }

    public static <E extends Enum<E>> List<String> names(Class<E> type) {
        return Arrays.stream(type.getEnumConstants()).map(Enum::name).toList();
    }

    private static List<String> frequencyNames() {
        return Arrays.stream(Frequency.values())
                .map(frequency -> frequency.name() + " (" + frequency.paymentsPerYear() + ")")
                .toList();
    }
}
