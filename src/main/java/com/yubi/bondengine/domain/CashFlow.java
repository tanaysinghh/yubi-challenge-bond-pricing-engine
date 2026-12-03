package com.yubi.bondengine.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record CashFlow(
        int periodNumber,
        LocalDate accrualStartDate,
        LocalDate accrualEndDate,
        LocalDate paymentDate,
        BigDecimal yearFraction,
        BigDecimal couponAmount,
        BigDecimal principalAmount,
        boolean stub) {

    public CashFlow {
        Objects.requireNonNull(accrualStartDate, "accrualStartDate");
        Objects.requireNonNull(accrualEndDate, "accrualEndDate");
        Objects.requireNonNull(paymentDate, "paymentDate");
        Objects.requireNonNull(yearFraction, "yearFraction");
        Objects.requireNonNull(couponAmount, "couponAmount");
        Objects.requireNonNull(principalAmount, "principalAmount");
        if (periodNumber < 1) {
            throw new IllegalArgumentException("Period number must start at 1: " + periodNumber);
        }
        if (!accrualEndDate.isAfter(accrualStartDate)) {
            throw new IllegalArgumentException(
                    "Accrual end " + accrualEndDate + " must be after start " + accrualStartDate);
        }
        if (yearFraction.signum() < 0 || couponAmount.signum() < 0 || principalAmount.signum() < 0) {
            throw new IllegalArgumentException("Cash flow amounts and year fraction must not be negative");
        }
    }

    public BigDecimal totalAmount() {
        return couponAmount.add(principalAmount);
    }
}
