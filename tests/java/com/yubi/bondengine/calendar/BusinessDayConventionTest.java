package com.yubi.bondengine.calendar;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessDayConventionTest {

    @ParameterizedTest(name = "{0} on {1} with {2} -> {3}")
    @CsvSource({
            "2025-05-31, WEEKENDS, UNADJUSTED,         2025-05-31",
            "2025-05-31, WEEKENDS, FOLLOWING,          2025-06-02",
            "2025-05-31, WEEKENDS, MODIFIED_FOLLOWING, 2025-05-30",
            "2025-05-31, WEEKENDS, PRECEDING,          2025-05-30",
            "2025-05-17, WEEKENDS, MODIFIED_FOLLOWING, 2025-05-19",
            "2025-06-02, WEEKENDS, FOLLOWING,          2025-06-02",
            "2025-03-31, NSE,      FOLLOWING,          2025-04-01",
            "2025-03-31, NSE,      MODIFIED_FOLLOWING, 2025-03-28",
            "2025-03-31, NSE,      PRECEDING,          2025-03-28",
            "2025-03-31, WEEKENDS, MODIFIED_FOLLOWING, 2025-03-31",
            "2025-08-15, NSE,      FOLLOWING,          2025-08-18",
            "2025-08-15, NSE,      MODIFIED_FOLLOWING, 2025-08-18",
            "2025-08-15, NSE,      PRECEDING,          2025-08-14",
            "2025-10-22, NSE,      PRECEDING,          2025-10-20",
            "2025-10-21, NSE,      FOLLOWING,          2025-10-23"
    })
    void adjustsDates(LocalDate date, String calendarName, BusinessDayConvention convention, LocalDate expected) {
        HolidayCalendar calendar = HolidayCalendars.byName(calendarName);

        assertThat(convention.adjust(date, calendar)).isEqualTo(expected);
    }
}
