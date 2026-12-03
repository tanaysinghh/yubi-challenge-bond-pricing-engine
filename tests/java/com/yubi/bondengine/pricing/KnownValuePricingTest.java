package com.yubi.bondengine.pricing;

import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class KnownValuePricingTest {

    private static final Map<String, Function<PricingResult, BigDecimal>> FIELDS = Map.of(
            "cleanPrice", PricingResult::cleanPrice,
            "dirtyPrice", PricingResult::dirtyPrice,
            "accruedInterest", PricingResult::accruedInterest,
            "yieldToMaturity", PricingResult::yieldToMaturity,
            "macaulayDuration", PricingResult::macaulayDuration,
            "modifiedDuration", PricingResult::modifiedDuration);

    private final BondPricer pricer = new BondPricer();

    @ParameterizedTest(name = "{0} [source: {1}]")
    @CsvFileSource(resources = "/pricing/known-values.csv", numLinesToSkip = 1)
    void matchesIndependentlyPublishedValue(String caseName, String source, BigDecimal face, BigDecimal coupon,
                                            int frequency, String dayCount, boolean endOfMonth,
                                            LocalDate issue, LocalDate maturity, LocalDate settlement,
                                            BigDecimal yield, BigDecimal cleanPrice, String field,
                                            BigDecimal expected, int decimals) {
        Bond bond = Bond.builder()
                .faceValue(face)
                .couponRate(coupon)
                .frequency(Frequency.ofPaymentsPerYear(frequency))
                .dayCount(DayCountConventions.byName(dayCount))
                .endOfMonth(endOfMonth)
                .issueDate(issue)
                .maturityDate(maturity)
                .build();

        PricingResult result = yield != null
                ? pricer.priceFromYield(bond, settlement, yield)
                : pricer.priceFromCleanPrice(bond, settlement, cleanPrice);

        BigDecimal halfUnitInLastPlace = BigDecimal.ONE.movePointLeft(decimals).divide(BigDecimal.valueOf(2));
        assertThat(FIELDS.get(field).apply(result)).isCloseTo(expected, within(halfUnitInLastPlace));
    }
}
