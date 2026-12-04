package com.yubi.bondengine.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yubi.bondengine.api.JsonSupport;
import com.yubi.bondengine.api.PricingService;
import com.yubi.bondengine.api.RequestMapper;
import com.yubi.bondengine.api.ResponseMapper;
import com.yubi.bondengine.batch.BatchPricingEngine;
import com.yubi.bondengine.batch.CachingScheduleProvider;
import com.yubi.bondengine.batch.RequestPricer;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BatchFileRunnerTest {

    private static final Path SAMPLE_CSV = Path.of("data", "sample-bonds.csv");
    private static final Path SAMPLE_JSON = Path.of("data", "sample-bonds.json");

    private static ValidatorFactory validators;
    private static BatchPricingEngine engine;
    private static CachingScheduleProvider cache;
    private static BatchFileRunner runner;
    private static final ObjectMapper JSON = JsonSupport.objectMapper();

    @TempDir
    Path out;

    @BeforeAll
    static void start() {
        validators = Validation.buildDefaultValidatorFactory();
        engine = new BatchPricingEngine(4, 64);
        cache = new CachingScheduleProvider(new CashFlowScheduleGenerator(), 10_000);
        PricingService service = new PricingService(validators.getValidator(), new RequestMapper(),
                new ResponseMapper(), new RequestPricer(cache), engine);
        runner = new BatchFileRunner(service, JSON, cache::stats, engine.parallelism());
    }

    @AfterAll
    static void stop() {
        engine.close();
        validators.close();
    }

    @Test
    void pricesTheSampleCsvAndWritesBothResultFiles() throws IOException {
        RunSummary summary = runner.run(SAMPLE_CSV, out, BatchFileRunner.DEFAULT_CHUNK_SIZE);

        assertThat(summary.count()).isEqualTo(50);
        assertThat(summary.failed()).isEqualTo(4);
        assertThat(summary.succeeded()).isEqualTo(46);
        assertThat(summary.p99Millis()).isGreaterThanOrEqualTo(summary.p50Millis());
        assertThat(summary.format()).contains("bonds           50  (46 ok, 4 failed)");

        List<String> csv = Files.readAllLines(out.resolve(BatchFileRunner.CSV_RESULTS));
        assertThat(csv).hasSize(51);
        assertThat(csv.getFirst()).startsWith("index,id,status,settlementDate");

        JsonNode json = JSON.readTree(out.resolve(BatchFileRunner.JSON_RESULTS).toFile());
        assertThat(json.get("summary").get("count").asInt()).isEqualTo(50);
        JsonNode results = json.get("results");
        List<String> inputIds = inputIds();
        for (int i = 0; i < results.size(); i++) {
            assertThat(results.get(i).get("index").asInt()).isEqualTo(i);
            assertThat(results.get(i).get("id").asText()).isEqualTo(inputIds.get(i));
            boolean expectedFailure = inputIds.get(i).startsWith("X");
            assertThat(results.get(i).get("status").asText()).isEqualTo(expectedFailure ? "ERROR" : "OK");
        }
    }

    @Test
    void sampleResultsMatchPublishedValues() throws IOException {
        runner.run(SAMPLE_CSV, out, BatchFileRunner.DEFAULT_CHUNK_SIZE);
        JsonNode results = JSON.readTree(out.resolve(BatchFileRunner.JSON_RESULTS).toFile()).get("results");

        assertThat(results.get(2).get("result").get("cleanPricePer100").asText()).startsWith("94.63436");
        assertThat(results.get(30).get("id").asText()).isEqualTo("I01-sebi-circular-par");
        assertThat(results.get(30).get("result").get("cleanPricePer100").asText())
                .startsWith("100.000000000000000000000");
        assertThat(results.get(32).get("result").get("exCoupon").asBoolean()).isTrue();
        assertThat(results.get(33).get("result").get("redemptionDate").asText()).isEqualTo("2026-03-30");
    }

    @Test
    void smallChunksGiveTheSameOutputAsOneChunk() throws IOException {
        Path whole = Files.createDirectory(out.resolve("whole"));
        Path chunked = Files.createDirectory(out.resolve("chunked"));

        runner.run(SAMPLE_CSV, whole, 10_000);
        runner.run(SAMPLE_CSV, chunked, 7);

        assertThat(withoutLatency(chunked.resolve(BatchFileRunner.CSV_RESULTS)))
                .isEqualTo(withoutLatency(whole.resolve(BatchFileRunner.CSV_RESULTS)));
    }

    @Test
    void pricesTheSampleJson() throws IOException {
        RunSummary summary = runner.run(SAMPLE_JSON, out, BatchFileRunner.DEFAULT_CHUNK_SIZE);

        assertThat(summary.count()).isEqualTo(5);
        assertThat(summary.failed()).isEqualTo(1);
        JsonNode results = JSON.readTree(out.resolve(BatchFileRunner.JSON_RESULTS).toFile()).get("results");
        assertThat(results.get(4).get("error").get("type").asText()).isEqualTo("/problems/unknown-convention");
        assertThat(results.get(1).get("result").get("yieldToMaturity").asText()).startsWith("0.092400628445");
        assertThat(results.get(3).get("result").get("settlementDate").asText()).isEqualTo("2008-02-15");
    }

    @Test
    void malformedRowsFailAloneWithTheirLineNumber() throws IOException {
        Path input = out.resolve("rows.csv");
        String good = "PRICE,1000,0.05,2024-01-15,2029-01-15,2025-03-01,0.05";
        Files.writeString(input, String.join("\n",
                "operation,faceValue,couponRate,issueDate,maturityDate,settlementDate,yield,endOfMonth",
                good + ",false",
                good + ",maybe",
                good,
                "\"PRICE,1000",
                good + ",\"true\"",
                ""), StandardCharsets.UTF_8);

        RunSummary summary = runner.run(input, out, 2);

        assertThat(summary.count()).isEqualTo(5);
        assertThat(summary.failed()).isEqualTo(3);
        JsonNode results = JSON.readTree(out.resolve(BatchFileRunner.JSON_RESULTS).toFile()).get("results");
        assertThat(results.get(1).get("error").get("detail").asText()).isEqualTo("endOfMonth: must be true or false");
        assertThat(results.get(2).get("error").get("detail").asText()).contains("line 4 has 7 fields");
        assertThat(results.get(3).get("error").get("detail").asText()).contains("unterminated quoted field");
        assertThat(results.get(4).get("status").asText()).isEqualTo("OK");
    }

    @Test
    void unknownColumnRejectsTheWholeFile() throws IOException {
        Path input = out.resolve("typo.csv");
        Files.writeString(input, "operation,faceValue,coupon_rate\nPRICE,100,0.05\n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> runner.run(input, out, 10))
                .isInstanceOf(BatchInput.InputFormatException.class)
                .hasMessageContaining("[coupon_rate]");
    }

    @Test
    void unsupportedExtensionAndEmptyFileAreRejected() throws IOException {
        Path text = Files.writeString(out.resolve("bonds.txt"), "x");
        Path empty = Files.writeString(out.resolve("empty.csv"), "");

        assertThatThrownBy(() -> runner.run(text, out, 10)).hasMessageContaining("use .csv or .json");
        assertThatThrownBy(() -> runner.run(empty, out, 10)).hasMessageContaining("is empty");
    }

    @Test
    void stressGeneratorIsDeterministicAndPriceable() throws IOException {
        Path first = out.resolve("a.csv");
        Path second = out.resolve("b.csv");

        StressDataGenerator.generate(first, 2_000, 100, 42);
        StressDataGenerator.generate(second, 2_000, 100, 42);
        RunSummary summary = runner.run(first, out, 500);

        assertThat(Files.readAllBytes(first)).isEqualTo(Files.readAllBytes(second));
        assertThat(Files.readAllLines(first)).hasSize(2_001);
        assertThat(summary.count()).isEqualTo(2_000);
        assertThat(summary.failed()).isLessThan(20);
        assertThat(summary.cacheMisses()).isLessThanOrEqualTo(100);
    }

    private static List<String> inputIds() throws IOException {
        List<String> ids = new ArrayList<>();
        List<String> lines = Files.readAllLines(SAMPLE_CSV);
        for (String line : lines.subList(1, lines.size())) {
            ids.add(line.substring(0, line.indexOf(',')));
        }
        return ids;
    }

    private static List<String> withoutLatency(Path csv) throws IOException {
        int latencyColumn = ResultCsvWriter.COLUMNS.indexOf("latencyMicros");
        return Files.readAllLines(csv).stream()
                .map(line -> {
                    List<String> fields = new ArrayList<>(BatchCsv.parseLine(line));
                    fields.set(latencyColumn, "");
                    return String.join("|", fields);
                })
                .toList();
    }
}
