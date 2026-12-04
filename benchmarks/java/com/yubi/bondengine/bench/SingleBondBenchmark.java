package com.yubi.bondengine.bench;

import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.IndianCorporateBond;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.pricing.BondPricer;
import com.yubi.bondengine.time.Frequency;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.SampleTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 2)
@Measurement(iterations = 5, time = 2)
@Fork(1)
public class SingleBondBenchmark {

    @Param({"GENERIC_10Y_SEMI_ANNUAL", "INDIAN_CORPORATE_10Y", "MONTHLY_30Y"})
    public String bond;

    private final BondPricer pricer = new BondPricer();
    private Bond terms;
    private LocalDate settlement;
    private BigDecimal yield;
    private BigDecimal cleanPer100;

    @Setup
    public void setUp() {
        settlement = LocalDate.of(2026, 12, 4);
        switch (bond) {
            case "GENERIC_10Y_SEMI_ANNUAL" -> {
                terms = Bond.builder().faceValue("1000").couponRate("0.05").frequency(Frequency.SEMI_ANNUAL)
                        .issueDate(LocalDate.of(2025, 1, 15)).maturityDate(LocalDate.of(2035, 1, 15)).build();
                yield = new BigDecimal("0.0625");
            }
            case "INDIAN_CORPORATE_10Y" -> {
                terms = IndianCorporateBond.of(new BigDecimal("1000000"), new BigDecimal("0.0745"),
                        LocalDate.of(2025, 4, 1), LocalDate.of(2035, 4, 1));
                yield = new BigDecimal("0.0712");
            }
            case "MONTHLY_30Y" -> {
                terms = Bond.builder().faceValue("1000").couponRate("0.0625").frequency(Frequency.MONTHLY)
                        .endOfMonth(true).issueDate(LocalDate.of(2025, 1, 31))
                        .maturityDate(LocalDate.of(2055, 1, 31)).build();
                yield = new BigDecimal("0.065");
            }
            default -> throw new IllegalArgumentException(bond);
        }
        cleanPer100 = pricer.priceFromYield(terms, settlement, yield).cleanPricePer100();
    }

    @Benchmark
    public PricingResult priceFromYield() {
        return pricer.priceFromYield(terms, settlement, yield);
    }

    @Benchmark
    public PricingResult yieldFromPrice() {
        return pricer.priceFromCleanPrice(terms, settlement, cleanPer100);
    }
}
