package com.yubi.bondengine.pricing;

import com.yubi.bondengine.numeric.Precision;

import java.math.BigDecimal;
import java.util.Objects;

public record PricingConventions(boolean simpleInterestInFinalPeriod, BigDecimal effectiveMetricsBump) {

    public static final PricingConventions DEFAULT = new PricingConventions(true, Precision.ONE_BASIS_POINT);

    public PricingConventions {
        Objects.requireNonNull(effectiveMetricsBump, "effectiveMetricsBump");
        if (effectiveMetricsBump.signum() <= 0) {
            throw new IllegalArgumentException("Bump size must be positive: " + effectiveMetricsBump);
        }
    }

    public PricingConventions withSimpleInterestInFinalPeriod(boolean simple) {
        return new PricingConventions(simple, effectiveMetricsBump);
    }
}
