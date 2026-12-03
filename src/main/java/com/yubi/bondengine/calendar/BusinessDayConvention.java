package com.yubi.bondengine.calendar;

import java.time.LocalDate;
import java.time.YearMonth;

public enum BusinessDayConvention {

    UNADJUSTED {
        @Override
        public LocalDate adjust(LocalDate date, HolidayCalendar calendar) {
            return date;
        }
    },

    FOLLOWING {
        @Override
        public LocalDate adjust(LocalDate date, HolidayCalendar calendar) {
            return calendar.rollForward(date);
        }
    },

    MODIFIED_FOLLOWING {
        @Override
        public LocalDate adjust(LocalDate date, HolidayCalendar calendar) {
            LocalDate following = calendar.rollForward(date);
            return YearMonth.from(following).equals(YearMonth.from(date)) ? following : calendar.rollBackward(date);
        }
    },

    PRECEDING {
        @Override
        public LocalDate adjust(LocalDate date, HolidayCalendar calendar) {
            return calendar.rollBackward(date);
        }
    };

    public abstract LocalDate adjust(LocalDate date, HolidayCalendar calendar);
}
