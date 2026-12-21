package com.hsp.common.time;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.money.InrFormat;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-010 AC-2.3: amounts and dates in messages read the same as on the screens (shared {@code format-cases.json}). */
class FormatCasesTest {

    private static final JsonNode DATA = read();

    private static JsonNode read() {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/format-cases.json")));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read the shared format cases", e);
        }
    }

    static Stream<Arguments> inr() {
        return DATA.get("inr").valueStream().map(n -> Arguments.of(n.get("input").asString(), n.get("expected").asString()));
    }

    static Stream<Arguments> dateOnly() {
        return DATA.get("dateOnly").valueStream().map(n -> Arguments.of(n.get("input").asString(), n.get("expected").asString()));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("inr")
    void amountsAsOnTheScreen(String input, String expected) {
        assertThat(InrFormat.format(new BigDecimal(input))).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("dateOnly")
    void datesAsOnTheScreen(String input, String expected) {
        assertThat(DateText.date(LocalDate.parse(input))).isEqualTo(expected);
    }

    @Test
    void monthAndDateTimeInIndiaTime() {
        assertThat(DateText.month(YearMonth.of(2026, 12))).isEqualTo("Dec 2026");
        assertThat(DateText.dateTime(Instant.parse("2026-12-16T20:00:00Z"))).isEqualTo("17-Dec-2026 01:30");
    }
}
