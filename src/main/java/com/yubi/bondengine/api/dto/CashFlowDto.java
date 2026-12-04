package com.yubi.bondengine.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CashFlowDto(
        int periodNumber,
        LocalDate accrualStartDate,
        LocalDate accrualEndDate,
        LocalDate paymentDate,
        BigDecimal yearFraction,
        BigDecimal couponAmount,
        BigDecimal principalAmount,
        boolean stub) {
}
