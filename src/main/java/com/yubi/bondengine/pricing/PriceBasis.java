package com.yubi.bondengine.pricing;

import com.yubi.bondengine.numeric.Precision;

import java.math.BigDecimal;
import java.util.Objects;

public enum PriceBasis {

    PER_100 {
        @Override
        public BigDecimal toAmount(BigDecimal price, BigDecimal faceValue) {
            return Precision.divide(Precision.multiply(price, faceValue), HUNDRED);
        }
    },

    AMOUNT {
        @Override
        public BigDecimal toAmount(BigDecimal price, BigDecimal faceValue) {
            return price;
        }
    };

    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public abstract BigDecimal toAmount(BigDecimal price, BigDecimal faceValue);

    public static BigDecimal per100(BigDecimal amount, BigDecimal faceValue) {
        Objects.requireNonNull(amount, "amount");
        return Precision.divide(Precision.multiply(amount, HUNDRED), faceValue);
    }
}
