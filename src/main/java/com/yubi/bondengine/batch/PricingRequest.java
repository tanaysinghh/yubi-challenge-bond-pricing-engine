package com.yubi.bondengine.batch;

import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.pricing.PriceBasis;
import com.yubi.bondengine.pricing.PricingConventions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record PricingRequest(
        Operation operation,
        Bond bond,
        LocalDate settlementDate,
        BigDecimal value,
        PriceBasis priceBasis,
        PricingConventions conventions) {

    public enum Operation {
        PRICE,
        YIELD
    }

    public PricingRequest {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(bond, "bond");
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(priceBasis, "priceBasis");
        Objects.requireNonNull(conventions, "conventions");
    }

    public static PricingRequest priceFromYield(Bond bond, LocalDate settlementDate, BigDecimal yield) {
        return new PricingRequest(Operation.PRICE, bond, settlementDate, yield, PriceBasis.PER_100,
                PricingConventions.DEFAULT);
    }

    public static PricingRequest yieldFromCleanPrice(Bond bond, LocalDate settlementDate, BigDecimal cleanPrice,
                                                     PriceBasis basis) {
        return new PricingRequest(Operation.YIELD, bond, settlementDate, cleanPrice, basis,
                PricingConventions.DEFAULT);
    }
}
