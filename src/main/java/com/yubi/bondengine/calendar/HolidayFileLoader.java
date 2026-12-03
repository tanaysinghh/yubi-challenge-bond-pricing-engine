package com.yubi.bondengine.calendar;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

public final class HolidayFileLoader {

    static final String HEADER = "date,description";

    private HolidayFileLoader() {
    }

    public static List<LocalDate> loadResource(String resourcePath) {
        InputStream stream = HolidayFileLoader.class.getClassLoader().getResourceAsStream(resourcePath);
        if (stream == null) {
            throw new IllegalArgumentException("Holiday resource not found on classpath: " + resourcePath);
        }
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return parse(reader, resourcePath);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read holiday resource " + resourcePath, e);
        }
    }

    public static List<LocalDate> parse(Reader reader, String sourceName) throws IOException {
        BufferedReader lines = new BufferedReader(reader);
        String header = lines.readLine();
        if (header == null || !header.strip().equalsIgnoreCase(HEADER)) {
            throw new IllegalArgumentException(sourceName + ": expected header '" + HEADER + "'");
        }
        List<LocalDate> holidays = new ArrayList<>();
        int lineNumber = 1;
        String line;
        while ((line = lines.readLine()) != null) {
            lineNumber++;
            if (line.isBlank()) {
                continue;
            }
            holidays.add(parseDate(line, lineNumber, sourceName));
        }
        return List.copyOf(holidays);
    }

    private static LocalDate parseDate(String line, int lineNumber, String sourceName) {
        int separator = line.indexOf(',');
        String dateText = (separator < 0 ? line : line.substring(0, separator)).strip();
        try {
            return LocalDate.parse(dateText);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(
                    sourceName + " line " + lineNumber + ": invalid ISO date '" + dateText + "'", e);
        }
    }
}
