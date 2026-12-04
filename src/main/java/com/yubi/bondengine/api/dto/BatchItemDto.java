package com.yubi.bondengine.api.dto;

import com.yubi.bondengine.api.validation.ValidDate;
import com.yubi.bondengine.api.validation.ValidDecimal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BatchItemDto(
        @Size(max = 100) String id,
        @NotBlank String operation,
        @NotNull @Valid BondTermsDto bond,
        @ValidDate String settlementDate,
        @ValidDate String tradeDate,
        @ValidDecimal(min = "-0.99", minInclusive = false, max = "10") String yield,
        @ValidDecimal(min = "0", minInclusive = false, max = "1e15") String cleanPrice,
        String priceBasis,
        PricingOptionsDto pricing) {
}
