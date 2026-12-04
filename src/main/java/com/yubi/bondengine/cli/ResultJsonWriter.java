package com.yubi.bondengine.cli;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.yubi.bondengine.api.dto.BatchItemResultDto;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class ResultJsonWriter implements AutoCloseable {

    private final JsonGenerator generator;
    private final ObjectWriter writer;
    private boolean finished;

    ResultJsonWriter(Path path, ObjectMapper mapper, String input) throws IOException {
        this.generator = mapper.getFactory().createGenerator(Files.newBufferedWriter(path, StandardCharsets.UTF_8));
        this.writer = mapper.writer().without(SerializationFeature.FLUSH_AFTER_WRITE_VALUE);
        generator.writeStartObject();
        generator.writeStringField("input", input);
        generator.writeArrayFieldStart("results");
    }

    void write(BatchItemResultDto result) throws IOException {
        generator.writeRaw('\n');
        writer.writeValue(generator, result);
    }

    void finish(RunSummary summary) throws IOException {
        generator.writeEndArray();
        generator.writeFieldName("summary");
        writer.writeValue(generator, summary);
        generator.writeEndObject();
        finished = true;
    }

    @Override
    public void close() throws IOException {
        if (!finished) {
            generator.writeEndArray();
            generator.writeEndObject();
        }
        generator.close();
    }
}
