package com.yubi.bondengine.api.dto;

import com.yubi.bondengine.api.validation.ValidDate;
import com.yubi.bondengine.api.validation.ValidDecimal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record BondTermsDto(
        String preset,
        @NotBlank @ValidDecimal(min = "0", minInclusive = false, max = "1e15") String faceValue,
        @NotBlank @ValidDecimal(min = "0", max = "1") String couponRate,
        @NotBlank @ValidDate String issueDate,
        @NotBlank @ValidDate String maturityDate,
        String frequency,
        String dayCount,
        String calendar,
        String couponBusinessDayConvention,
        String maturityBusinessDayConvention,
        Boolean endOfMonth,
        String stubConvention,
        @Min(0) @Max(30) Integer settlementLagDays,
        @Min(0) @Max(365) Integer exCouponDays,
        String exCouponDayType,
        Boolean accrueToAdjustedMaturity) {

    public static BondTermsDto of(String preset, String faceValue, String couponRate, String issueDate,
                                  String maturityDate) {
        return new BondTermsDto(preset, faceValue, couponRate, issueDate, maturityDate, null, null, null, null,
                null, null, null, null, null, null, null);
    }
}
