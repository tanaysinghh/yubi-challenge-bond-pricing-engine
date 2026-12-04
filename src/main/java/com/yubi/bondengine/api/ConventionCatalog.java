package com.yubi.bondengine.api;

import com.yubi.bondengine.api.dto.BatchRequestDto;
import com.yubi.bondengine.api.dto.ConventionsDto;
import com.yubi.bondengine.batch.PricingRequest;
import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.calendar.HolidayCalendar;
import com.yubi.bondengine.calendar.HolidayCalendars;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.BondPreset;
import com.yubi.bondengine.domain.ExCouponDayType;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.pricing.DiscountDateMode;
import com.yubi.bondengine.pricing.PriceBasis;
import com.yubi.bondengine.time.Frequency;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ConventionCatalog {

    private ConventionCatalog() {
    }

    public static ConventionsDto describe() {
        return new ConventionsDto(
                DayCountConventions.all().stream()
                        .map(dc -> new ConventionsDto.NamedConvention(dc.name(), DayCountConventions.aliases(dc)))
                        .toList(),
                HolidayCalendars.all().stream().map(ConventionCatalog::calendar).toList(),
                ConventionParser.names(BusinessDayConvention.class),
                Arrays.stream(Frequency.values())
                        .map(f -> new ConventionsDto.FrequencyConvention(f.name(), f.paymentsPerYear()))
                        .toList(),
                ConventionParser.names(StubConvention.class),
                ConventionParser.names(ExCouponDayType.class),
                ConventionParser.names(DiscountDateMode.class),
                ConventionParser.names(PriceBasis.class),
                ConventionParser.names(PricingRequest.Operation.class),
                Arrays.stream(BondPreset.values()).map(ConventionCatalog::preset).toList(),
                limits());
    }

    private static ConventionsDto.CalendarConvention calendar(HolidayCalendar calendar) {
        List<Integer> years = new ArrayList<>(HolidayCalendars.holidayYears(calendar));
        String note = years.isEmpty()
                ? "Saturdays and Sundays only"
                : "NSE trading holidays for " + years.getFirst() + "-" + years.getLast()
                        + "; other years fall back to weekends only. Trading holidays approximate settlement holidays.";
        return new ConventionsDto.CalendarConvention(calendar.name(), HolidayCalendars.aliases(calendar), years, note);
    }

    private static ConventionsDto.PresetConvention preset(BondPreset preset) {
        Bond template = preset.builder()
                .faceValue("100")
                .couponRate("0")
                .issueDate(LocalDate.of(2000, 1, 3))
                .maturityDate(LocalDate.of(2001, 1, 3))
                .build();
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("frequency", template.frequency().name());
        defaults.put("dayCount", template.dayCount().name());
        defaults.put("calendar", template.calendar().name());
        defaults.put("couponBusinessDayConvention", template.couponBusinessDayConvention().name());
        defaults.put("maturityBusinessDayConvention", template.maturityBusinessDayConvention().name());
        defaults.put("endOfMonth", template.endOfMonth());
        defaults.put("stubConvention", template.stubConvention().name());
        defaults.put("settlementLagDays", template.settlementLagDays());
        defaults.put("exCouponDays", template.exCouponDays());
        defaults.put("exCouponDayType", template.exCouponDayType().name());
        defaults.put("accrueToAdjustedMaturity", template.accrueToAdjustedMaturity());
        return new ConventionsDto.PresetConvention(preset.name(), preset.description(), defaults);
    }

    private static Map<String, Object> limits() {
        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("maxBatchItems", BatchRequestDto.MAX_ITEMS);
        limits.put("yieldExclusiveMin", "-0.99");
        limits.put("yieldMax", Precision.MAX_YIELD.toPlainString());
        limits.put("maxTenorYears", RequestMapper.MAX_TENOR_YEARS);
        limits.put("significantDigits", Precision.SIGNIFICANT_DIGITS);
        return limits;
    }
}
