package com.yubi.bondengine.domain;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendar;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConvention;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.time.CouponCycle;
import com.yubi.bondengine.time.Frequency;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record Bond(
        BigDecimal faceValue,
        BigDecimal couponRate,
        Frequency frequency,
        LocalDate issueDate,
        LocalDate maturityDate,
        DayCountConvention dayCount,
        BusinessDayConvention businessDayConvention,
        HolidayCalendar calendar,
        boolean endOfMonth,
        int settlementLagDays,
        StubConvention stubConvention) {

    public Bond {
        Objects.requireNonNull(faceValue, "faceValue");
        Objects.requireNonNull(couponRate, "couponRate");
        Objects.requireNonNull(frequency, "frequency");
        Objects.requireNonNull(issueDate, "issueDate");
        Objects.requireNonNull(maturityDate, "maturityDate");
        Objects.requireNonNull(dayCount, "dayCount");
        Objects.requireNonNull(businessDayConvention, "businessDayConvention");
        Objects.requireNonNull(calendar, "calendar");
        Objects.requireNonNull(stubConvention, "stubConvention");
        if (faceValue.signum() <= 0) {
            throw new IllegalArgumentException("Face value must be positive: " + faceValue);
        }
        if (couponRate.signum() < 0) {
            throw new IllegalArgumentException("Coupon rate must not be negative: " + couponRate);
        }
        if (!maturityDate.isAfter(issueDate)) {
            throw new IllegalArgumentException(
                    "Maturity " + maturityDate + " must be after issue " + issueDate);
        }
        if (settlementLagDays < 0) {
            throw new IllegalArgumentException("Settlement lag must not be negative: " + settlementLagDays);
        }
    }

    public CouponCycle couponCycle() {
        LocalDate anchor = stubConvention.generatedBackwardFromMaturity() ? maturityDate : issueDate;
        return new CouponCycle(anchor, frequency, endOfMonth);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private BigDecimal faceValue;
        private BigDecimal couponRate;
        private Frequency frequency = Frequency.SEMI_ANNUAL;
        private LocalDate issueDate;
        private LocalDate maturityDate;
        private DayCountConvention dayCount = DayCountConventions.ACT_ACT_ICMA;
        private BusinessDayConvention businessDayConvention = BusinessDayConvention.FOLLOWING;
        private HolidayCalendar calendar = HolidayCalendars.WEEKENDS;
        private boolean endOfMonth;
        private int settlementLagDays = 1;
        private StubConvention stubConvention = StubConvention.SHORT_FIRST;

        private Builder() {
        }

        public Builder faceValue(BigDecimal faceValue) {
            this.faceValue = faceValue;
            return this;
        }

        public Builder faceValue(String faceValue) {
            return faceValue(new BigDecimal(faceValue));
        }

        public Builder couponRate(BigDecimal couponRate) {
            this.couponRate = couponRate;
            return this;
        }

        public Builder couponRate(String couponRate) {
            return couponRate(new BigDecimal(couponRate));
        }

        public Builder frequency(Frequency frequency) {
            this.frequency = frequency;
            return this;
        }

        public Builder issueDate(LocalDate issueDate) {
            this.issueDate = issueDate;
            return this;
        }

        public Builder maturityDate(LocalDate maturityDate) {
            this.maturityDate = maturityDate;
            return this;
        }

        public Builder dayCount(DayCountConvention dayCount) {
            this.dayCount = dayCount;
            return this;
        }

        public Builder businessDayConvention(BusinessDayConvention businessDayConvention) {
            this.businessDayConvention = businessDayConvention;
            return this;
        }

        public Builder calendar(HolidayCalendar calendar) {
            this.calendar = calendar;
            return this;
        }

        public Builder endOfMonth(boolean endOfMonth) {
            this.endOfMonth = endOfMonth;
            return this;
        }

        public Builder settlementLagDays(int settlementLagDays) {
            this.settlementLagDays = settlementLagDays;
            return this;
        }

        public Builder stubConvention(StubConvention stubConvention) {
            this.stubConvention = stubConvention;
            return this;
        }

        public Bond build() {
            return new Bond(faceValue, couponRate, frequency, issueDate, maturityDate, dayCount,
                    businessDayConvention, calendar, endOfMonth, settlementLagDays, stubConvention);
        }
    }
}
