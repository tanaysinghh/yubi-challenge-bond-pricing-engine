package com.yubi.bondengine.pricing;

import java.math.BigDecimal;

public interface PriceFunction {

    PriceSensitivity evaluate(BigDecimal yield);

    BigDecimal minimumYield();

    default BigDecimal price(BigDecimal yield) {
        return evaluate(yield).price();
    }
}
