package com.yubi.bondengine.api.dto;

import java.util.List;
import java.util.Map;

public record ConventionsDto(
        List<NamedConvention> dayCounts,
        List<CalendarConvention> calendars,
        List<String> businessDayConventions,
        List<FrequencyConvention> frequencies,
        List<String> stubConventions,
        List<String> exCouponDayTypes,
        List<String> discountDateModes,
        List<String> priceBases,
        List<String> operations,
        List<PresetConvention> presets,
        Map<String, Object> limits) {

    public record NamedConvention(String name, List<String> aliases) {
    }

    public record CalendarConvention(String name, List<String> aliases, List<Integer> holidayYears, String note) {
    }

    public record FrequencyConvention(String name, int paymentsPerYear) {
    }

    public record PresetConvention(String name, String description, Map<String, Object> defaults) {
    }
}
