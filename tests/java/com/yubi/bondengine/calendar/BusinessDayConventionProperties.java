package com.yubi.bondengine.calendar;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.time.api.Dates;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessDayConventionProperties {

    @Provide
    Arbitrary<LocalDate> dates() {
        return Dates.dates().between(LocalDate.of(2023, 1, 1), LocalDate.of(2027, 12, 31));
    }

    @Provide
    Arbitrary<HolidayCalendar> calendars() {
        return Arbitraries.of(HolidayCalendars.WEEKENDS, HolidayCalendars.nse());
    }

    @Provide
    Arbitrary<BusinessDayConvention> adjustingConventions() {
        return Arbitraries.of(BusinessDayConvention.FOLLOWING, BusinessDayConvention.MODIFIED_FOLLOWING,
                BusinessDayConvention.PRECEDING);
    }

    @Property
    void adjustedDateIsABusinessDay(@ForAll("dates") LocalDate date,
                                    @ForAll("calendars") HolidayCalendar calendar,
                                    @ForAll("adjustingConventions") BusinessDayConvention convention) {
        assertThat(calendar.isBusinessDay(convention.adjust(date, calendar))).isTrue();
    }

    @Property
    void businessDaysAreNeverMoved(@ForAll("dates") LocalDate date,
                                   @ForAll("calendars") HolidayCalendar calendar,
                                   @ForAll BusinessDayConvention convention) {
        if (calendar.isBusinessDay(date)) {
            assertThat(convention.adjust(date, calendar)).isEqualTo(date);
        }
    }

    @Property
    void modifiedFollowingStaysInTheSameMonth(@ForAll("dates") LocalDate date,
                                              @ForAll("calendars") HolidayCalendar calendar) {
        LocalDate adjusted = BusinessDayConvention.MODIFIED_FOLLOWING.adjust(date, calendar);

        assertThat(YearMonth.from(adjusted)).isEqualTo(YearMonth.from(date));
    }

    @Property
    void precedingAndFollowingBracketTheDate(@ForAll("dates") LocalDate date,
                                             @ForAll("calendars") HolidayCalendar calendar) {
        LocalDate preceding = BusinessDayConvention.PRECEDING.adjust(date, calendar);
        LocalDate following = BusinessDayConvention.FOLLOWING.adjust(date, calendar);

        assertThat(preceding).isBeforeOrEqualTo(date);
        assertThat(following).isAfterOrEqualTo(date);
        assertThat(preceding.datesUntil(following).filter(calendar::isBusinessDay).count())
                .isLessThanOrEqualTo(1);
    }

    @Property
    void adjustmentIsMonotonic(@ForAll("dates") LocalDate first,
                               @ForAll("dates") LocalDate second,
                               @ForAll("calendars") HolidayCalendar calendar,
                               @ForAll BusinessDayConvention convention) {
        LocalDate earlier = first.isBefore(second) ? first : second;
        LocalDate later = first.isBefore(second) ? second : first;

        assertThat(convention.adjust(earlier, calendar)).isBeforeOrEqualTo(convention.adjust(later, calendar));
    }

    @Property
    void addingBusinessDaysLandsOnBusinessDays(@ForAll("dates") LocalDate date,
                                               @ForAll("calendars") HolidayCalendar calendar,
                                               @ForAll("lags") int lag) {
        LocalDate settled = calendar.addBusinessDays(date, lag);

        assertThat(calendar.isBusinessDay(settled)).isTrue();
        assertThat(settled).isAfterOrEqualTo(date);
        long businessDaysStrictlyBetween = settled.isAfter(date)
                ? date.plusDays(1).datesUntil(settled).filter(calendar::isBusinessDay).count()
                : 0;
        assertThat(businessDaysStrictlyBetween).isEqualTo(Math.max(lag - 1, 0));
    }

    @Provide
    Arbitrary<Integer> lags() {
        return Arbitraries.integers().between(0, 10);
    }
}
