package com.yubi.bondengine.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record PricingResult(
        LocalDate settlementDate,
        BigDecimal cleanPrice,
        BigDecimal dirtyPrice,
        BigDecimal accruedInterest,
        BigDecimal yieldToMaturity,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity) {

    public PricingResult {
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(cleanPrice, "cleanPrice");
        Objects.requireNonNull(dirtyPrice, "dirtyPrice");
        Objects.requireNonNull(accruedInterest, "accruedInterest");
        Objects.requireNonNull(yieldToMaturity, "yieldToMaturity");
        Objects.requireNonNull(macaulayDuration, "macaulayDuration");
        Objects.requireNonNull(modifiedDuration, "modifiedDuration");
        Objects.requireNonNull(convexity, "convexity");
    }
}
