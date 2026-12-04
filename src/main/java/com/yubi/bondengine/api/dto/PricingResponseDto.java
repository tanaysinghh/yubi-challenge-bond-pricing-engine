package com.yubi.bondengine.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PricingResponseDto(
        LocalDate settlementDate,
        LocalDate redemptionDate,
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
        int solverIterations,
        List<CashFlowDto> cashFlows) {
}
