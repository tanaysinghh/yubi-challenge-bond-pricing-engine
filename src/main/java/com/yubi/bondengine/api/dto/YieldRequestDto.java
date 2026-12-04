package com.yubi.bondengine.api.dto;

import com.yubi.bondengine.api.validation.ValidDate;
import com.yubi.bondengine.api.validation.ValidDecimal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record YieldRequestDto(
        @NotNull @Valid BondTermsDto bond,
        @ValidDate String settlementDate,
        @ValidDate String tradeDate,
        @NotBlank @ValidDecimal(min = "0", minInclusive = false, max = "1e15") String cleanPrice,
        String priceBasis,
        PricingOptionsDto pricing) {

    public BatchItemDto asItem() {
        return new BatchItemDto(null, "YIELD", bond, settlementDate, tradeDate, null, cleanPrice, priceBasis, pricing);
    }
}
