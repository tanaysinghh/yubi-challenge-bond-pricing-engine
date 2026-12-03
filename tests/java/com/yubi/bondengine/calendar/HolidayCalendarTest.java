package com.yubi.bondengine.calendar;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.Year;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HolidayCalendarTest {

    private final HolidayCalendar weekends = HolidayCalendars.WEEKENDS;
    private final HolidayCalendar nse = HolidayCalendars.nse();

    @ParameterizedTest(name = "{0} business day on weekend calendar: {1}")
    @CsvSource({
            "2025-08-15, true",
            "2025-08-16, false",
            "2025-08-17, false",
            "2025-08-18, true"
    })
    void weekendCalendarClosesOnlyOnSaturdayAndSunday(LocalDate date, boolean businessDay) {
        assertThat(weekends.isBusinessDay(date)).isEqualTo(businessDay);
        assertThat(weekends.isHoliday(date)).isEqualTo(!businessDay);
    }

    @ParameterizedTest(name = "NSE {0} business day: {1}")
    @CsvSource({
            "2025-08-15, false",
            "2025-08-14, true",
            "2025-10-21, false",
            "2025-10-22, false",
            "2025-10-23, true",
            "2026-01-26, false",
            "2026-11-08, false",
            "2026-12-24, true"
    })
    void nseCalendarClosesOnListedHolidaysAndWeekends(LocalDate date, boolean businessDay) {
        assertThat(nse.isBusinessDay(date)).isEqualTo(businessDay);
    }

    @Test
    void nseCalendarIsLoadedFromResourceFile() {
        HolidayListCalendar calendar = (HolidayListCalendar) nse;

        assertThat(calendar.name()).isEqualTo("NSE");
        assertThat(calendar.holidays()).hasSize(29);
        assertThat(calendar.holidays().first()).isEqualTo(LocalDate.of(2025, 2, 26));
        assertThat(calendar.holidays().last()).isEqualTo(LocalDate.of(2026, 12, 25));
        assertThat(calendar.holidays()).allSatisfy(date -> assertThat(date.getDayOfWeek().getValue()).isLessThan(6));
    }

    @Test
    void nseCalendarIsASingleton() {
        assertThat(HolidayCalendars.nse()).isSameAs(HolidayCalendars.nse());
        assertThat(HolidayCalendars.byName("nse")).isSameAs(nse);
        assertThat(HolidayCalendars.byName("weekends")).isSameAs(weekends);
    }

    @Test
    void rejectsUnknownCalendarName() {
        assertThatThrownBy(() -> HolidayCalendars.byName("LSE")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> HolidayCalendars.byName(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rollsForwardAndBackwardAroundHolidayWeekendBlock() {
        LocalDate independenceDay = LocalDate.of(2025, 8, 15);

        assertThat(nse.rollForward(independenceDay)).isEqualTo(LocalDate.of(2025, 8, 18));
        assertThat(nse.rollBackward(LocalDate.of(2025, 8, 17))).isEqualTo(LocalDate.of(2025, 8, 14));
        assertThat(nse.rollForward(LocalDate.of(2025, 8, 14))).isEqualTo(LocalDate.of(2025, 8, 14));
    }

    @Test
    void addsBusinessDaysForSettlementLag() {
        assertThat(nse.addBusinessDays(LocalDate.of(2025, 8, 14), 1)).isEqualTo(LocalDate.of(2025, 8, 18));
        assertThat(nse.addBusinessDays(LocalDate.of(2025, 10, 20), 1)).isEqualTo(LocalDate.of(2025, 10, 23));
        assertThat(nse.addBusinessDays(LocalDate.of(2025, 10, 20), 2)).isEqualTo(LocalDate.of(2025, 10, 24));
        assertThat(nse.addBusinessDays(LocalDate.of(2025, 8, 18), -1)).isEqualTo(LocalDate.of(2025, 8, 14));
        assertThat(weekends.addBusinessDays(LocalDate.of(2025, 8, 16), 0)).isEqualTo(LocalDate.of(2025, 8, 18));
        assertThat(weekends.addBusinessDays(LocalDate.of(2025, 8, 13), 0)).isEqualTo(LocalDate.of(2025, 8, 13));
    }

    @Test
    void yearsOutsideTheHolidayFileFallBackToWeekendsOnly() {
        LocalDate republicDay2030 = LocalDate.of(2030, 1, 28);

        assertThat(nse.isBusinessDay(republicDay2030)).isTrue();
        assertThat(nse.isBusinessDay(LocalDate.of(2030, 1, 26))).isFalse();
    }

    @Test
    void failsFastWhenNoBusinessDayCanBeFound() {
        List<LocalDate> everyDay = Year.of(2025).atDay(1).datesUntil(LocalDate.of(2027, 1, 1)).toList();
        HolidayCalendar closed = new HolidayListCalendar("CLOSED", everyDay);

        assertThatThrownBy(() -> closed.rollForward(LocalDate.of(2025, 6, 1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no business day");
    }
}
