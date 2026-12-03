package com.yubi.bondengine.calendar;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HolidayFileLoaderTest {

    @Test
    void parsesDatesAndSkipsBlankLines() throws IOException {
        String csv = "date,description\n2025-01-26,Republic Day\n\n2025-08-15,Independence Day\n";

        List<LocalDate> dates = HolidayFileLoader.parse(new StringReader(csv), "inline");

        assertThat(dates).containsExactly(LocalDate.of(2025, 1, 26), LocalDate.of(2025, 8, 15));
    }

    @Test
    void acceptsDateOnlyRows() throws IOException {
        List<LocalDate> dates = HolidayFileLoader.parse(new StringReader("date,description\n2025-12-25\n"), "inline");

        assertThat(dates).containsExactly(LocalDate.of(2025, 12, 25));
    }

    @Test
    void rejectsMissingHeader() {
        assertThatThrownBy(() -> HolidayFileLoader.parse(new StringReader("2025-12-25,Christmas\n"), "inline"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("header");
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> HolidayFileLoader.parse(new StringReader(""), "inline"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reportsLineNumberOfMalformedDate() {
        String csv = "date,description\n2025-12-25,Christmas\n2025-02-30,Not a date\n";

        assertThatThrownBy(() -> HolidayFileLoader.parse(new StringReader(csv), "inline"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("line 3")
                .hasMessageContaining("2025-02-30");
    }

    @Test
    void rejectsMissingResource() {
        assertThatThrownBy(() -> HolidayFileLoader.loadResource("calendars/does-not-exist.csv"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");
    }
}
