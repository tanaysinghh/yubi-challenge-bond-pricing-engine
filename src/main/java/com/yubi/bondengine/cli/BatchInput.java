package com.yubi.bondengine.cli;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yubi.bondengine.api.RequestValidationException;
import com.yubi.bondengine.api.dto.BatchItemDto;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public abstract sealed class BatchInput implements AutoCloseable permits BatchInput.Csv, BatchInput.Json {

    public static BatchInput open(Path path, ObjectMapper json) throws IOException {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".csv")) {
            return new Csv(path);
        }
        if (name.endsWith(".json")) {
            return new Json(path, json);
        }
        throw new InputFormatException("Unsupported input format for " + path + "; use .csv or .json");
    }

    public abstract List<InputItem> next(int maxItems) throws IOException;

    @Override
    public abstract void close() throws IOException;

    public static final class InputFormatException extends IOException {

        private static final long serialVersionUID = 1L;

        public InputFormatException(String message) {
            super(message);
        }
    }

    static final class Csv extends BatchInput {

        private final BufferedReader reader;
        private final List<String> header;
        private long lineNumber = 1;

        Csv(Path path) throws IOException {
            this.reader = Files.newBufferedReader(path, StandardCharsets.UTF_8);
            String first = reader.readLine();
            if (first == null) {
                reader.close();
                throw new InputFormatException(path + " is empty; expected a header row");
            }
            this.header = BatchCsv.parseLine(stripBom(first)).stream().map(String::strip).toList();
            List<String> unknown = header.stream().filter(column -> !BatchCsv.COLUMNS.contains(column)).toList();
            if (!unknown.isEmpty()) {
                reader.close();
                throw new InputFormatException("Unknown CSV columns " + unknown + "; supported: " + BatchCsv.COLUMNS);
            }
            if (!header.contains("operation") || !header.contains("faceValue")) {
                reader.close();
                throw new InputFormatException("CSV header must include at least operation and faceValue");
            }
        }

        @Override
        public List<InputItem> next(int maxItems) throws IOException {
            List<InputItem> items = new ArrayList<>(maxItems);
            String line;
            while (items.size() < maxItems && (line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                items.add(parse(lineNumber, line));
            }
            return items;
        }

        private InputItem parse(long line, String text) {
            List<String> fields;
            try {
                fields = BatchCsv.parseLine(text);
            } catch (RequestValidationException malformed) {
                return new InputItem(line, null, () -> {
                    throw malformed;
                });
            }
            String id = header.indexOf("id") >= 0 && header.indexOf("id") < fields.size()
                    ? fields.get(header.indexOf("id")).strip() : null;
            if (fields.size() != header.size()) {
                RequestValidationException wrongWidth = new RequestValidationException("row",
                        "line " + line + " has " + fields.size() + " fields but the header has " + header.size());
                return new InputItem(line, id, () -> {
                    throw wrongWidth;
                });
            }
            Map<String, String> row = new HashMap<>();
            for (int i = 0; i < header.size(); i++) {
                row.put(header.get(i), fields.get(i));
            }
            return new InputItem(line, id, () -> BatchCsv.toItem(row));
        }

        @Override
        public void close() throws IOException {
            reader.close();
        }

        private static String stripBom(String line) {
            return line.startsWith("﻿") ? line.substring(1) : line;
        }
    }

    static final class Json extends BatchInput {

        private final ObjectMapper mapper;
        private final JsonParser parser;
        private long index;
        private boolean finished;

        Json(Path path, ObjectMapper mapper) throws IOException {
            this.mapper = mapper;
            this.parser = mapper.getFactory().createParser(path.toFile());
            JsonToken first = parser.nextToken();
            if (first == JsonToken.START_OBJECT) {
                JsonToken field = parser.nextToken();
                if (field != JsonToken.FIELD_NAME || !"items".equals(parser.currentName())
                        || parser.nextToken() != JsonToken.START_ARRAY) {
                    parser.close();
                    throw new InputFormatException("JSON input must be an array or an object whose first field is \"items\"");
                }
            } else if (first != JsonToken.START_ARRAY) {
                parser.close();
                throw new InputFormatException("JSON input must be an array or {\"items\": [...]}");
            }
        }

        @Override
        public List<InputItem> next(int maxItems) throws IOException {
            List<InputItem> items = new ArrayList<>(maxItems);
            while (!finished && items.size() < maxItems) {
                JsonToken token = parser.nextToken();
                if (token == JsonToken.END_ARRAY || token == null) {
                    finished = true;
                    break;
                }
                JsonNode node = mapper.readTree(parser);
                long position = index++;
                String id = node != null && node.hasNonNull("id") ? node.get("id").asText() : null;
                items.add(new InputItem(position, id, () -> convert(node)));
            }
            return items;
        }

        private BatchItemDto convert(JsonNode node) {
            if (node == null || node.isNull()) {
                throw new RequestValidationException("item", "must not be null");
            }
            try {
                return mapper.treeToValue(node, BatchItemDto.class);
            } catch (IOException invalid) {
                throw new RequestValidationException("item", firstLine(invalid.getMessage()));
            }
        }

        private static String firstLine(String message) {
            if (message == null) {
                return "unreadable item";
            }
            int newline = message.indexOf('\n');
            return newline < 0 ? message : message.substring(0, newline);
        }

        @Override
        public void close() throws IOException {
            parser.close();
        }
    }
}
