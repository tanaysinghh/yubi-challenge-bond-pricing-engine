package com.yubi.bondengine.daycount;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DayCountConventions {

    public static final DayCountConvention THIRTY_360_US = new Thirty360Us();
    public static final DayCountConvention THIRTY_360_EUROPEAN = new Thirty360European();
    public static final DayCountConvention ACT_360 = new Actual360();
    public static final DayCountConvention ACT_365_FIXED = new Actual365Fixed();
    public static final DayCountConvention ACT_ACT_ICMA = new ActualActualIcma();
    public static final DayCountConvention ACT_ACT_SEBI = new ActualActualSebi();

    private static final List<DayCountConvention> ALL =
            List.of(THIRTY_360_US, THIRTY_360_EUROPEAN, ACT_360, ACT_365_FIXED, ACT_ACT_ICMA, ACT_ACT_SEBI);

    private static final Map<String, DayCountConvention> BY_NAME = buildIndex();

    private DayCountConventions() {
    }

    public static List<DayCountConvention> all() {
        return ALL;
    }

    public static DayCountConvention byName(String name) {
        DayCountConvention convention = BY_NAME.get(normalize(name));
        if (convention == null) {
            throw new IllegalArgumentException("Unknown day-count convention: " + name
                    + ". Supported: " + BY_NAME.keySet());
        }
        return convention;
    }

    private static Map<String, DayCountConvention> buildIndex() {
        Map<String, DayCountConvention> index = new LinkedHashMap<>();
        register(index, THIRTY_360_US, "30U/360", "30/360 US", "30/360", "BOND BASIS");
        register(index, THIRTY_360_EUROPEAN, "30E/360", "30/360 EUROPEAN", "EUROBOND BASIS");
        register(index, ACT_360, "ACT/360", "ACTUAL/360");
        register(index, ACT_365_FIXED, "ACT/365F", "ACT/365 FIXED", "ACTUAL/365 FIXED");
        register(index, ACT_ACT_ICMA, "ACT/ACT ICMA", "ACT/ACT ISMA", "ACTUAL/ACTUAL ICMA");
        register(index, ACT_ACT_SEBI, "ACT/ACT SEBI", "ACTUAL/ACTUAL SEBI", "ACT/ACT INDIA");
        return Map.copyOf(index);
    }

    private static void register(Map<String, DayCountConvention> index, DayCountConvention convention,
                                 String... aliases) {
        for (String alias : aliases) {
            index.put(normalize(alias), convention);
        }
    }

    private static String normalize(String name) {
        if (name == null) {
            throw new IllegalArgumentException("Day-count convention name is required");
        }
        return name.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
    }
}
