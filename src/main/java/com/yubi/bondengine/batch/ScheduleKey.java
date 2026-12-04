package com.yubi.bondengine.batch;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendar;
import com.yubi.bondengine.daycount.DayCountConvention;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.time.Frequency;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ScheduleKey(
        BigDecimal faceValue,
        BigDecimal couponRate,
        Frequency frequency,
        LocalDate issueDate,
        LocalDate maturityDate,
        DayCountConvention dayCount,
        BusinessDayConvention couponBusinessDayConvention,
        BusinessDayConvention maturityBusinessDayConvention,
        HolidayCalendar calendar,
        boolean endOfMonth,
        StubConvention stubConvention,
        boolean accrueToAdjustedMaturity) {

    public static ScheduleKey of(Bond bond) {
        return new ScheduleKey(
                bond.faceValue(),
                bond.couponRate(),
                bond.frequency(),
                bond.issueDate(),
                bond.maturityDate(),
                bond.dayCount(),
                bond.couponBusinessDayConvention(),
                bond.maturityBusinessDayConvention(),
                bond.calendar(),
                bond.endOfMonth(),
                bond.stubConvention(),
                bond.accrueToAdjustedMaturity());
    }
}
