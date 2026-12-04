package com.yubi.bondengine.domain;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.time.Frequency;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class IndianCorporateBond {

    public static final int RECORD_DATE_CALENDAR_DAYS = 15;

    private IndianCorporateBond() {
    }

    public static Bond.Builder builder() {
        return Bond.builder()
                .frequency(Frequency.ANNUAL)
                .dayCount(DayCountConventions.ACT_ACT_SEBI)
                .calendar(HolidayCalendars.nse())
                .couponBusinessDayConvention(BusinessDayConvention.FOLLOWING)
                .maturityBusinessDayConvention(BusinessDayConvention.PRECEDING)
                .accrueToAdjustedMaturity(true)
                .settlementLagDays(1)
                .stubConvention(StubConvention.SHORT_FIRST)
                .exCouponCalendarDays(RECORD_DATE_CALENDAR_DAYS)
                .endOfMonth(false);
    }

    public static Bond of(BigDecimal faceValue, BigDecimal couponRate, LocalDate issueDate, LocalDate maturityDate) {
        return builder()
                .faceValue(faceValue)
                .couponRate(couponRate)
                .issueDate(issueDate)
                .maturityDate(maturityDate)
                .build();
    }
}
