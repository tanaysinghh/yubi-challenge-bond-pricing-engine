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
        BigDecimal yieldToMaturity,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01,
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
        Objects.requireNonNull(yieldToMaturity, "yieldToMaturity");
        Objects.requireNonNull(macaulayDuration, "macaulayDuration");
        Objects.requireNonNull(modifiedDuration, "modifiedDuration");
        Objects.requireNonNull(convexity, "convexity");
        Objects.requireNonNull(dv01, "dv01");
        Objects.requireNonNull(effectiveDuration, "effectiveDuration");
        Objects.requireNonNull(effectiveConvexity, "effectiveConvexity");
        cashFlows = List.copyOf(Objects.requireNonNull(cashFlows, "cashFlows"));
        if (solverIterations < 0) {
            throw new IllegalArgumentException("Solver iterations must not be negative: " + solverIterations);
        }
    }
}
