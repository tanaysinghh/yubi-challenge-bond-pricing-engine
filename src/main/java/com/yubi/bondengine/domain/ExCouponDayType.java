package com.yubi.bondengine.domain;

import com.yubi.bondengine.calendar.HolidayCalendar;

import java.time.LocalDate;

public enum ExCouponDayType {

    BUSINESS_DAYS {
        @Override
        public LocalDate firstExCouponDate(LocalDate couponDate, int days, HolidayCalendar calendar) {
            return calendar.addBusinessDays(couponDate, -days);
        }
    },

    CALENDAR_DAYS {
        @Override
        public LocalDate firstExCouponDate(LocalDate couponDate, int days, HolidayCalendar calendar) {
            return recordDate(couponDate, days, calendar).plusDays(1);
        }
    };

    public abstract LocalDate firstExCouponDate(LocalDate couponDate, int days, HolidayCalendar calendar);

    public static LocalDate recordDate(LocalDate couponDate, int days, HolidayCalendar calendar) {
        return calendar.rollBackward(couponDate.minusDays(days));
    }
}
