package com.yubi.bondengine.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record PricingResult(
        LocalDate settlementDate,
        BigDecimal cleanPrice,
        BigDecimal dirtyPrice,
        BigDecimal accruedInterest,
        BigDecimal cleanPricePer100,
        BigDecimal dirtyPricePer100,
        BigDecimal accruedPer100,
        BigDecimal yieldToMaturity,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01,
        BigDecimal dv01Per100,
        BigDecimal effectiveDuration,
        BigDecimal effectiveConvexity,
        boolean exCoupon,
        List<CashFlow> cashFlows,
        int solverIterations) {

    public PricingResult {
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(cleanPrice, "cleanPrice");
        Objects.requireNonNull(dirtyPrice, "dirtyPrice");
        Objects.requireNonNull(accruedInterest, "accruedInterest");
        Objects.requireNonNull(cleanPricePer100, "cleanPricePer100");
        Objects.requireNonNull(dirtyPricePer100, "dirtyPricePer100");
        Objects.requireNonNull(accruedPer100, "accruedPer100");
        Objects.requireNonNull(yieldToMaturity, "yieldToMaturity");
        Objects.requireNonNull(macaulayDuration, "macaulayDuration");
        Objects.requireNonNull(modifiedDuration, "modifiedDuration");
        Objects.requireNonNull(convexity, "convexity");
        Objects.requireNonNull(dv01, "dv01");
        Objects.requireNonNull(dv01Per100, "dv01Per100");
        Objects.requireNonNull(effectiveDuration, "effectiveDuration");
        Objects.requireNonNull(effectiveConvexity, "effectiveConvexity");
        cashFlows = List.copyOf(Objects.requireNonNull(cashFlows, "cashFlows"));
        if (solverIterations < 0) {
            throw new IllegalArgumentException("Solver iterations must not be negative: " + solverIterations);
        }
    }
}
