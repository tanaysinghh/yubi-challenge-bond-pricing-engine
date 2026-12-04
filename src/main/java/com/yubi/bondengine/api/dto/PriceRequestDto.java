package com.yubi.bondengine.api.dto;

import com.yubi.bondengine.api.validation.ValidDate;
import com.yubi.bondengine.api.validation.ValidDecimal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PriceRequestDto(
        @NotNull @Valid BondTermsDto bond,
        @ValidDate String settlementDate,
        @ValidDate String tradeDate,
        @NotBlank @ValidDecimal(min = "-0.99", minInclusive = false, max = "10") String yield,
        PricingOptionsDto pricing) {

    public BatchItemDto asItem() {
        return new BatchItemDto(null, "PRICE", bond, settlementDate, tradeDate, yield, null, null, pricing);
    }
}
