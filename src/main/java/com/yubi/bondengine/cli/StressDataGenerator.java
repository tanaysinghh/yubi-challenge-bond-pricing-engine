package com.yubi.bondengine.cli;

import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

public final class StressDataGenerator {

    private static final List<String> FREQUENCIES = List.of("ANNUAL", "SEMI_ANNUAL", "QUARTERLY", "MONTHLY");
    private static final List<String> DAY_COUNTS = List.of("30U/360", "30E/360", "ACT/360", "ACT/365F",
            "ACT/ACT ICMA", "ACT/ACT SEBI");
    private static final List<String> STUBS = List.of("SHORT_FIRST", "LONG_FIRST", "SHORT_LAST", "LONG_LAST");
    private static final List<String> ROLLS = List.of("FOLLOWING", "MODIFIED_FOLLOWING", "PRECEDING", "UNADJUSTED");
    private static final LocalDate FIRST_ISSUE = LocalDate.of(2012, 1, 1);
    private static final int ISSUE_WINDOW_DAYS = 5_000;

    private StressDataGenerator() {
    }

    public static long generate(Path output, int count, int distinctBonds, long seed) throws IOException {
        if (count < 1 || distinctBonds < 1) {
            throw new IllegalArgumentException("Count and distinct bonds must be positive");
        }
        SplittableRandom random = new SplittableRandom(seed);
        List<Map<String, String>> bonds = new ArrayList<>(distinctBonds);
        for (int b = 0; b < distinctBonds; b++) {
            bonds.add(bond(random, b));
        }
        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            writer.write(String.join(",", BatchCsv.COLUMNS));
            writer.newLine();
            for (int i = 0; i < count; i++) {
                Map<String, String> row = new HashMap<>(bonds.get(random.nextInt(distinctBonds)));
                row.put("id", "S%06d".formatted(i + 1));
                LocalDate issue = LocalDate.parse(row.get("issueDate"));
                LocalDate maturity = LocalDate.parse(row.get("maturityDate"));
                long life = maturity.toEpochDay() - issue.toEpochDay();
                row.put("settlementDate", issue.plusDays(1 + random.nextLong(Math.max(1, life - 30))).toString());
                if (random.nextBoolean()) {
                    row.put("operation", "PRICE");
                    row.put("yield", decimal(0.01 + random.nextDouble() * 0.14, 6));
                } else {
                    row.put("operation", "YIELD");
                    row.put("cleanPrice", decimal(85 + random.nextDouble() * 25, 4));
                }
                if (random.nextInt(10) == 0) {
                    row.put("discountDateMode", "ACTUAL_PAYMENT");
                }
                for (int c = 0; c < BatchCsv.COLUMNS.size(); c++) {
                    if (c > 0) {
                        writer.write(',');
                    }
                    writer.write(BatchCsv.escape(row.getOrDefault(BatchCsv.COLUMNS.get(c), "")));
                }
                writer.newLine();
            }
        }
        return count;
    }

    private static Map<String, String> bond(SplittableRandom random, int number) {
        Map<String, String> bond = new HashMap<>();
        LocalDate issue = FIRST_ISSUE.plusDays(random.nextInt(ISSUE_WINDOW_DAYS));
        int kind = random.nextInt(10);
        int tenorMonths = 12 + random.nextInt(348);
        LocalDate maturity = issue.plusMonths(tenorMonths);
        bond.put("issueDate", issue.toString());
        bond.put("couponRate", decimal(0.02 + random.nextDouble() * 0.11, 4));
        if (kind < 4) {
            bond.put("preset", "INDIAN_CORPORATE");
            bond.put("faceValue", random.nextBoolean() ? "1000000" : "100000");
        } else {
            bond.put("faceValue", random.nextBoolean() ? "100" : "1000");
            bond.put("frequency", FREQUENCIES.get(random.nextInt(FREQUENCIES.size())));
            bond.put("dayCount", DAY_COUNTS.get(random.nextInt(DAY_COUNTS.size())));
            bond.put("couponBusinessDayConvention", ROLLS.get(random.nextInt(ROLLS.size())));
            bond.put("maturityBusinessDayConvention", ROLLS.get(random.nextInt(ROLLS.size())));
            bond.put("calendar", random.nextInt(3) == 0 ? "NSE" : "WEEKENDS");
            if (kind == 4) {
                bond.put("couponRate", "0");
            }
            if (kind == 5) {
                maturity = maturity.plusDays(1 + random.nextInt(80));
                bond.put("stubConvention", STUBS.get(random.nextInt(STUBS.size())));
            }
            if (kind == 6) {
                bond.put("exCouponDays", Integer.toString(5 + random.nextInt(10)));
                bond.put("exCouponDayType", random.nextBoolean() ? "BUSINESS_DAYS" : "CALENDAR_DAYS");
            }
            if (kind == 7) {
                maturity = maturity.withDayOfMonth(maturity.lengthOfMonth());
                issue = issue.withDayOfMonth(issue.lengthOfMonth());
                bond.put("issueDate", issue.toString());
                bond.put("endOfMonth", "true");
            }
        }
        bond.put("maturityDate", maturity.toString());
        bond.put("id", "B" + number);
        return bond;
    }

    private static String decimal(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_EVEN).toPlainString();
    }
}
