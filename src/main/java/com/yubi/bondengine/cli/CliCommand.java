package com.yubi.bondengine.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yubi.bondengine.api.PricingService;
import com.yubi.bondengine.batch.BatchPricingEngine;
import com.yubi.bondengine.batch.CachingScheduleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

@Component
@Profile("cli")
public class CliCommand implements ApplicationRunner, ExitCodeGenerator {

    static final int OK = 0;
    static final int BAD_INPUT = 2;

    private final BatchFileRunner runner;
    private final String defaultInput;
    private final String defaultOutputDirectory;
    private final PrintStream out = System.out;
    private final PrintStream err = System.err;
    private int exitCode = OK;

    public CliCommand(PricingService service, ObjectMapper json, CachingScheduleProvider scheduleCache,
                      BatchPricingEngine engine,
                      @Value("${bond-engine.cli.input}") String defaultInput,
                      @Value("${bond-engine.cli.output-dir}") String defaultOutputDirectory) {
        this.runner = new BatchFileRunner(service, json, scheduleCache::stats, engine.parallelism());
        this.defaultInput = defaultInput;
        this.defaultOutputDirectory = defaultOutputDirectory;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        try {
            if (arguments.containsOption("generate")) {
                generate(arguments);
            } else {
                price(arguments);
            }
        } catch (NoSuchFileException missing) {
            err.println("Input file not found: " + missing.getFile());
            exitCode = BAD_INPUT;
        } catch (IOException | IllegalArgumentException failure) {
            err.println(failureMessage(failure));
            exitCode = BAD_INPUT;
        }
    }

    static String failureMessage(Exception failure) {
        if (failure instanceof FileSystemException fileFailure) {
            String reason = fileFailure instanceof AccessDeniedException ? "permission denied"
                    : fileFailure.getReason() != null ? fileFailure.getReason()
                    : fileFailure.getClass().getSimpleName();
            return "Batch failed: cannot access " + fileFailure.getFile() + " (" + reason + ")";
        }
        return "Batch failed: " + failure.getMessage();
    }

    private void price(ApplicationArguments arguments) throws IOException {
        Path input = Path.of(option(arguments, "input", defaultInput));
        Path outputDirectory = Path.of(option(arguments, "output-dir", defaultOutputDirectory));
        int chunkSize = Integer.parseInt(option(arguments, "chunk-size",
                Integer.toString(BatchFileRunner.DEFAULT_CHUNK_SIZE)));
        out.print(runner.run(input, outputDirectory, chunkSize).format());
    }

    private void generate(ApplicationArguments arguments) throws IOException {
        int count = Integer.parseInt(option(arguments, "generate", "100000"));
        Path output = Path.of(option(arguments, "output", "data/stress-bonds.csv"));
        int distinct = Integer.parseInt(option(arguments, "distinct-bonds", "2000"));
        long seed = Long.parseLong(option(arguments, "seed", "20261206"));
        StressDataGenerator.generate(output, count, distinct, seed);
        out.printf("Wrote %,d pricing requests over %,d distinct bonds to %s (seed %d)%n",
                count, distinct, output, seed);
    }

    private static String option(ApplicationArguments arguments, String name, String fallback) {
        List<String> values = arguments.getOptionValues(name);
        return values == null || values.isEmpty() || values.getFirst().isBlank() ? fallback : values.getFirst();
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
