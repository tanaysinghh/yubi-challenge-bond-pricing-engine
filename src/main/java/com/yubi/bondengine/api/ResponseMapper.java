package com.yubi.bondengine.api;

import com.yubi.bondengine.api.dto.CashFlowDto;
import com.yubi.bondengine.api.dto.PricingResponseDto;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;
import com.yubi.bondengine.domain.PricingResult;

public final class ResponseMapper {

    public PricingResponseDto toResponse(Bond bond, PricingResult result, boolean includeCashFlows) {
        return new PricingResponseDto(
                result.settlementDate(),
                bond.redemptionDate(),
                result.cleanPrice(),
                result.dirtyPrice(),
                result.accruedInterest(),
                result.cleanPricePer100(),
                result.dirtyPricePer100(),
                result.accruedPer100(),
                result.yieldToMaturity(),
                result.macaulayDuration(),
                result.modifiedDuration(),
                result.convexity(),
                result.dv01(),
                result.dv01Per100(),
                result.effectiveDuration(),
                result.effectiveConvexity(),
                result.exCoupon(),
                result.solverIterations(),
                includeCashFlows ? result.cashFlows().stream().map(ResponseMapper::toDto).toList() : null);
    }

    private static CashFlowDto toDto(CashFlow flow) {
        return new CashFlowDto(flow.periodNumber(), flow.accrualStartDate(), flow.accrualEndDate(),
                flow.paymentDate(), flow.yearFraction(), flow.couponAmount(), flow.principalAmount(), flow.stub());
    }
}
