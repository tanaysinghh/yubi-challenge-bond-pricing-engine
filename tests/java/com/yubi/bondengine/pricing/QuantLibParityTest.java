package com.yubi.bondengine.pricing;

import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

class QuantLibParityTest {

    private static final String REFERENCE = "/quantlib/reference.csv";
    private static final Path REPORT = Path.of("target", "quantlib-parity.txt");
    private static final Path DETAILS = Path.of("target", "quantlib-parity-details.csv");

    private static final BondPricer PRICER =
            new BondPricer(PricingConventions.DEFAULT.withSimpleInterestInFinalPeriod(false));

    private static final String WHOLE_PERIODS = "THIRTY_360_WHOLE_PERIODS";
    private static final String NOTIONAL_PERIODS = "ICMA_NOTIONAL_PERIODS";

    private record Metric(String name, String column, BigDecimal tolerance, boolean relative,
                          Function<Pricings, BigDecimal> ours) {

        String alignedColumn() {
            return "aligned" + Character.toUpperCase(column.charAt(0)) + column.substring(1);
        }
    }

    private record Pricings(PricingResult fromYield, PricingResult fromCleanPrice) {
    }

    private record Deviation(String id, BigDecimal value, String conventionDifference) {
    }

    private static final List<Metric> METRICS = List.of(
            new Metric("clean price per 100", "cleanPrice", new BigDecimal("1e-8"), false,
                    p -> p.fromYield().cleanPricePer100()),
            new Metric("dirty price per 100", "dirtyPrice", new BigDecimal("1e-8"), false,
                    p -> p.fromYield().dirtyPricePer100()),
            new Metric("accrued per 100", "accruedInterest", new BigDecimal("1e-8"), false,
                    p -> p.fromYield().accruedPer100()),
            new Metric("yield from clean price", "yieldFromCleanPrice", new BigDecimal("1e-10"), false,
                    p -> p.fromCleanPrice().yieldToMaturity()),
            new Metric("modified duration", "modifiedDuration", new BigDecimal("1e-8"), true,
                    p -> p.fromYield().modifiedDuration()),
            new Metric("convexity", "convexity", new BigDecimal("1e-8"), true,
                    p -> p.fromYield().convexity()));

    private static final Map<String, List<Deviation>> DEVIATIONS = new LinkedHashMap<>();
    private static final Map<String, List<Deviation>> RAW_QUANTLIB_DEVIATIONS = new LinkedHashMap<>();
    private static final List<String> DETAIL_ROWS = new ArrayList<>();
    private static int bonds;

    @BeforeAll
    static void compareEveryReferenceBond() throws IOException {
        METRICS.forEach(metric -> {
            DEVIATIONS.put(metric.name(), new ArrayList<>());
            RAW_QUANTLIB_DEVIATIONS.put(metric.name(), new ArrayList<>());
        });
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(QuantLibParityTest.class.getResourceAsStream(REFERENCE)),
                StandardCharsets.UTF_8))) {
            List<String> header = List.of(reader.readLine().split(","));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] fields = line.split(",", -1);
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 0; i < header.size(); i++) {
                    row.put(header.get(i), fields[i]);
                }
                compare(row);
                bonds++;
            }
        }
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, report(), StandardCharsets.UTF_8);
        Files.write(DETAILS, DETAIL_ROWS, StandardCharsets.UTF_8);
    }

    private static void compare(Map<String, String> row) {
        Bond bond = Bond.builder()
                .faceValue("100")
                .couponRate(row.get("couponRate"))
                .frequency(Frequency.valueOf(row.get("frequency")))
                .dayCount(DayCountConventions.byName(row.get("dayCount")))
                .issueDate(LocalDate.parse(row.get("issueDate")))
                .maturityDate(LocalDate.parse(row.get("maturityDate")))
                .stubConvention(StubConvention.valueOf(row.get("stubConvention")))
                .endOfMonth(Boolean.parseBoolean(row.get("endOfMonth")))
                .build();
        LocalDate settlement = LocalDate.parse(row.get("settlementDate"));
        String difference = row.get("conventionDifference");
        PricingResult fromYield = PRICER.priceFromYield(bond, settlement, new BigDecimal(row.get("yield")));
        Pricings aligned = new Pricings(fromYield,
                PRICER.priceFromCleanPrice(bond, settlement, new BigDecimal(row.get("alignedCleanPrice"))));
        List<String> detail = new ArrayList<>(List.of(row.get("id"), difference));
        for (Metric metric : METRICS) {
            BigDecimal deviation = deviation(metric, metric.ours().apply(aligned), row.get(metric.alignedColumn()));
            DEVIATIONS.get(metric.name()).add(new Deviation(row.get("id"), deviation, difference));
            detail.add(deviation.toString());
        }
        if (!difference.isEmpty()) {
            Pricings raw = new Pricings(fromYield,
                    PRICER.priceFromCleanPrice(bond, settlement, new BigDecimal(row.get("cleanPrice"))));
            for (Metric metric : METRICS) {
                BigDecimal deviation = deviation(metric, metric.ours().apply(raw), row.get(metric.column()));
                RAW_QUANTLIB_DEVIATIONS.get(metric.name()).add(new Deviation(row.get("id"), deviation, difference));
            }
        }
        DETAIL_ROWS.add(String.join(",", detail));
    }

    private static BigDecimal deviation(Metric metric, BigDecimal ours, String referenceText) {
        BigDecimal reference = new BigDecimal(referenceText);
        BigDecimal absolute = ours.subtract(reference).abs();
        return metric.relative()
                ? absolute.divide(reference.abs().max(BigDecimal.ONE), MathContext.DECIMAL64)
                : absolute;
    }

    private static String report() {
        StringBuilder text = new StringBuilder("QuantLib parity over " + bonds + " bonds\n");
        section(text, "Compared directly with QuantLib", DEVIATIONS, d -> d.conventionDifference().isEmpty(), true);
        section(text, "30/360 whole periods: QuantLib 30/360 day counts, regular periods counted as one",
                DEVIATIONS, d -> d.conventionDifference().equals(WHOLE_PERIODS), true);
        section(text, "ICMA notional periods: QuantLib ISMA day counter on the bond's own coupon cycle",
                DEVIATIONS, d -> d.conventionDifference().equals(NOTIONAL_PERIODS), true);
        section(text, "Same bonds against unaligned QuantLib (convention difference, not asserted)",
                RAW_QUANTLIB_DEVIATIONS, d -> true, false);
        return text.toString();
    }

    private static void section(StringBuilder text, String title, Map<String, List<Deviation>> source,
                                Predicate<Deviation> filter, boolean asserted) {
        long count = source.get(METRICS.getFirst().name()).stream().filter(filter).count();
        text.append(String.format("%n%s (%d bonds)%n", title, count));
        text.append(String.format("%-24s %-9s %-10s %-11s %-11s %s%n", "metric", "basis",
                asserted ? "tolerance" : "", "max", "mean", "worst"));
        for (Metric metric : METRICS) {
            List<Deviation> values = source.get(metric.name()).stream().filter(filter).toList();
            if (values.isEmpty()) {
                continue;
            }
            Deviation worst = values.stream().reduce((a, b) -> a.value().compareTo(b.value()) >= 0 ? a : b)
                    .orElseThrow();
            BigDecimal mean = values.stream().map(Deviation::value).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL64);
            text.append(String.format("%-24s %-9s %-10s %-11.2e %-11.2e %s%n", metric.name(),
                    metric.relative() ? "relative" : "absolute", asserted ? metric.tolerance().toString() : "",
                    worst.value(), mean, worst.id()));
        }
    }

    @Test
    void everyReferenceBondWasCompared() {
        assertThat(bonds).isEqualTo(500);
    }

    @Test
    void cleanPriceMatchesQuantLib() {
        assertWithinTolerance("clean price per 100");
    }

    @Test
    void dirtyPriceMatchesQuantLib() {
        assertWithinTolerance("dirty price per 100");
    }

    @Test
    void accruedInterestMatchesQuantLib() {
        assertWithinTolerance("accrued per 100");
    }

    @Test
    void yieldFromCleanPriceMatchesQuantLib() {
        assertWithinTolerance("yield from clean price");
    }

    @Test
    void modifiedDurationMatchesQuantLib() {
        assertWithinTolerance("modified duration");
    }

    @Test
    void convexityMatchesQuantLib() {
        assertWithinTolerance("convexity");
    }

    @Test
    void onlyTheTwoDocumentedConventionDifferencesAreAligned() {
        assertThat(DEVIATIONS.get(METRICS.getFirst().name()).stream()
                .map(Deviation::conventionDifference).filter(d -> !d.isEmpty()).distinct())
                .containsOnly(WHOLE_PERIODS, NOTIONAL_PERIODS);
    }

    private static void assertWithinTolerance(String name) {
        Metric metric = METRICS.stream().filter(m -> m.name().equals(name)).findFirst().orElseThrow();
        List<String> outside = DEVIATIONS.get(name).stream()
                .filter(d -> d.value().compareTo(metric.tolerance()) > 0)
                .map(d -> d.id() + "=" + d.value().round(new MathContext(3)))
                .toList();
        assertThat(outside).as(name + " outside " + metric.tolerance() + "; report in " + REPORT).isEmpty();
    }
}
