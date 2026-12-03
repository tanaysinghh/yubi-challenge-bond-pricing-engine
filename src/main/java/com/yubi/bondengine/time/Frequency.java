package com.yubi.bondengine.time;

import java.util.Arrays;

public enum Frequency {
    ANNUAL(1),
    SEMI_ANNUAL(2),
    QUARTERLY(4),
    MONTHLY(12);

    private final int paymentsPerYear;

    Frequency(int paymentsPerYear) {
        this.paymentsPerYear = paymentsPerYear;
    }

    public int paymentsPerYear() {
        return paymentsPerYear;
    }

    public int monthsPerPeriod() {
        return 12 / paymentsPerYear;
    }

    public static Frequency ofPaymentsPerYear(int paymentsPerYear) {
        return Arrays.stream(values())
                .filter(frequency -> frequency.paymentsPerYear == paymentsPerYear)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unsupported coupon frequency: " + paymentsPerYear + " payments per year"));
    }
}
