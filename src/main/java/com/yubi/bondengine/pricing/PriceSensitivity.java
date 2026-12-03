package com.yubi.bondengine.pricing;

import java.math.BigDecimal;
import java.util.Objects;

public record PriceSensitivity(
        BigDecimal price,
        BigDecimal firstDerivative,
        BigDecimal secondDerivative,
        BigDecimal timeWeightedPresentValue) {

    public PriceSensitivity {
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(firstDerivative, "firstDerivative");
        Objects.requireNonNull(secondDerivative, "secondDerivative");
        Objects.requireNonNull(timeWeightedPresentValue, "timeWeightedPresentValue");
    }
}
