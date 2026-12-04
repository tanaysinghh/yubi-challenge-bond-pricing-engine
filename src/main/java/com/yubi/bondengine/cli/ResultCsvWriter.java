package com.yubi.bondengine.cli;

import com.yubi.bondengine.api.dto.BatchItemResultDto;
import com.yubi.bondengine.api.dto.PricingResponseDto;

import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class ResultCsvWriter implements AutoCloseable {

    static final List<String> COLUMNS = List.of(
            "index", "id", "status", "settlementDate", "redemptionDate", "cleanPrice", "dirtyPrice",
            "accruedInterest", "cleanPricePer100", "dirtyPricePer100", "accruedPer100", "yieldToMaturity",
            "macaulayDuration", "modifiedDuration", "convexity", "dv01", "dv01Per100", "effectiveDuration",
            "effectiveConvexity", "exCoupon", "solverIterations", "latencyMicros", "errorType", "errorDetail");

    private final BufferedWriter writer;

    ResultCsvWriter(Path path) throws IOException {
        this.writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8);
        writer.write(String.join(",", COLUMNS));
        writer.newLine();
    }

    void write(BatchItemResultDto result, long latencyNanos) throws IOException {
        List<String> fields = new ArrayList<>(COLUMNS.size());
        fields.add(Integer.toString(result.index()));
        fields.add(result.id());
        fields.add(result.status().name());
        PricingResponseDto r = result.result();
        if (r != null) {
            fields.add(r.settlementDate().toString());
            fields.add(r.redemptionDate().toString());
            for (BigDecimal value : List.of(r.cleanPrice(), r.dirtyPrice(), r.accruedInterest(), r.cleanPricePer100(),
                    r.dirtyPricePer100(), r.accruedPer100(), r.yieldToMaturity(), r.macaulayDuration(),
                    r.modifiedDuration(), r.convexity(), r.dv01(), r.dv01Per100(), r.effectiveDuration(),
                    r.effectiveConvexity())) {
                fields.add(value.toPlainString());
            }
            fields.add(Boolean.toString(r.exCoupon()));
            fields.add(Integer.toString(r.solverIterations()));
        } else {
            for (int i = 0; i < 18; i++) {
                fields.add("");
            }
        }
        fields.add(Long.toString(latencyNanos / 1_000));
        fields.add(result.error() == null ? "" : result.error().type().toString());
        fields.add(result.error() == null ? "" : result.error().detail());
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(BatchCsv.escape(fields.get(i)));
        }
        writer.newLine();
    }

    @Override
    public void close() throws IOException {
        writer.close();
    }
}
